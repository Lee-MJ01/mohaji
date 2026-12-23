package com.ssafy.bu0305.config;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.ssafy.bu0305.ai.client.AiRateLimiter;
import com.ssafy.bu0305.config.RequestBudget.Quota;
import com.ssafy.bu0305.exception.ApiException;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.ssafy.bu0305.auth.LoginAdminArgumentResolver;
import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.auth.MemberSessionRegistry;
import com.ssafy.bu0305.auth.ViewerArgumentResolver;
import com.ssafy.bu0305.model.service.FileStorageService;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final EnjoyTripProperties props;
    private final AiRateLimiter aiRateLimiter;
    private final RequestBudget budget;
    @Value("${spring.web.resources.static-locations}")
    private String[] staticLocations;

    @Bean
    ServletListenerRegistrationBean<MemberSessionRegistry> memberSessionListener(MemberSessionRegistry sessions) {
        return new ServletListenerRegistrationBean<>(sessions);
    }

    @Override
    public void addInterceptors(InterceptorRegistry r) {
        // API 보호만 한다. 화면(Vue) 보호는 프론트 라우터 가드가 하고, 최종 권한 판단은 서버(서비스)가 한다.
        r.addInterceptor(new LoginInterceptor()).addPathPatterns("/api/members/me", "/api/members/me/**",
                "/api/rooms", "/api/rooms/**", "/api/friends", "/api/friends/**", "/api/taste/me",
                "/api/bookmarks", "/api/bookmarks/**", "/api/notifications", "/api/notifications/**")
                .excludePathPatterns("/api/rooms/join/*", "/api/rooms/{id}/expenses/receipt-image");
        r.addInterceptor(new AdminInterceptor()).addPathPatterns("/api/admin/**")
                .excludePathPatterns("/api/admin/auth/login");

        r.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                if (req.getDispatcherType() != DispatcherType.REQUEST || "OPTIONS".equals(req.getMethod())) {
                    return true;
                }
                aiRateLimiter.checkIp(req.getRemoteAddr());
                Object pattern = req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                // 기존 대화·스트림·추천은 서비스의 세션 한도를 그대로 쓴다.
                if (!"/api/ai/chat".equals(pattern) && !"/api/ai/chat/stream".equals(pattern)
                        && !"/api/ai/recommend".equals(pattern)) {
                    aiRateLimiter.check(req.getSession().getId());
                }
                return true;
            }
        }).addPathPatterns("/api/ai/chat", "/api/ai/chat/stream", "/api/ai/recommend",
                "/api/ai/rooms/{roomId}/briefing", "/api/rooms/{id}/taste/recommendations",
                "/api/rooms/{id}/expenses/receipt-scan");

        r.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
                if (req.getDispatcherType() == DispatcherType.REQUEST && !"OPTIONS".equals(req.getMethod())
                        && !budget.tryAcquire(Quota.minute("weather-ip", req.getRemoteAddr(), 60))) {
                    throw ApiException.tooManyRequests("날씨 조회가 많아요. 잠시 후 다시 시도해 주세요.");
                }
                return true;
            }
        }).addPathPatterns("/api/weather");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new LoginMemberArgumentResolver());
        resolvers.add(new LoginAdminArgumentResolver());
        resolvers.add(new ViewerArgumentResolver());
    }

    /** 정적 업로드는 공개 사진 분류만 제공한다. */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry r) {
        // 이름에 내용 해시가 들어간 빌드 파일은 바뀌지 않으므로 다시 받지 않게 한다
        r.addResourceHandler("/assets/**")
                .addResourceLocations(Arrays.stream(staticLocations).map(l -> l + (l.endsWith("/") ? "" : "/") + "assets/").toArray(String[]::new))
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        Path base = Path.of(props.upload().dir()).toAbsolutePath().normalize();
        for (String category : FileStorageService.PUBLIC_CATEGORIES) {
            String location = base.resolve(category).toUri().toString();
            r.addResourceHandler("/uploads/" + category + "/**")
                    .addResourceLocations(location.endsWith("/") ? location : location + "/")
                    .resourceChain(false).addResolver(new PathResourceResolver() {
                        @Override
                        protected boolean checkResource(Resource resource, Resource root) throws IOException {
                            return super.checkResource(resource, root)
                                    && resource.getFile().toPath().toRealPath().startsWith(base.toRealPath().resolve(category));
                        }
                    });
        }
    }
}
