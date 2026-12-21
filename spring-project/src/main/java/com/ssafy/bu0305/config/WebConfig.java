package com.ssafy.bu0305.config;

import java.nio.file.Path;
import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.ssafy.bu0305.auth.LoginAdminArgumentResolver;
import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;
import com.ssafy.bu0305.auth.ViewerArgumentResolver;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final EnjoyTripProperties props;

    @Override
    public void addInterceptors(InterceptorRegistry r) {
        // API 보호만 한다. 화면(Vue) 보호는 프론트 라우터 가드가 하고, 최종 권한 판단은 서버(서비스)가 한다.
        r.addInterceptor(new LoginInterceptor()).addPathPatterns("/api/members/me", "/api/members/me/**",
                "/api/rooms", "/api/rooms/**", "/api/friends", "/api/friends/**", "/api/taste/me",
                "/api/bookmarks", "/api/bookmarks/**", "/api/notifications", "/api/notifications/**")
                .excludePathPatterns("/api/rooms/join/*");
        r.addInterceptor(new AdminInterceptor()).addPathPatterns("/api/admin/**")
                .excludePathPatterns("/api/admin/auth/login");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new LoginMemberArgumentResolver());
        resolvers.add(new LoginAdminArgumentResolver());
        resolvers.add(new ViewerArgumentResolver());
    }

    /** 업로드 사진 : 프로젝트 밖 폴더를 /uploads/** 로 노출 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry r) {
        String dir = Path.of(props.upload().dir()).toAbsolutePath().normalize().toUri().toString();
        r.addResourceHandler("/uploads/**").addResourceLocations(dir.endsWith("/") ? dir : dir + "/");
    }
}
