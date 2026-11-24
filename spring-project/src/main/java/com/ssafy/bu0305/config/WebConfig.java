package com.ssafy.bu0305.config;

import java.nio.file.Path;
import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.ssafy.bu0305.auth.LoginMemberArgumentResolver;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final EnjoyTripProperties props;

    @Override
    public void addInterceptors(InterceptorRegistry r) {
        // 로그인 필요 화면/API (공개 계획 보기 등 "보기"는 API 에서 권한 판단)
        r.addInterceptor(new LoginInterceptor()).addPathPatterns(
                "/members/mypage", "/members/modify", "/api/members/me", "/api/members/me/**",
                "/plans", "/plans/new", "/plans/*/edit",
                "/hotplaces/new", "/hotplaces/*/edit", "/boards/new", "/boards/*/edit");
        // 관리자 전용
        r.addInterceptor(new AdminInterceptor()).addPathPatterns(
                "/admin", "/admin/**", "/api/admin/**", "/notices/new", "/notices/*/edit");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new LoginMemberArgumentResolver());
    }

    /** 업로드 사진 : 프로젝트 밖 폴더를 /uploads/** 로 노출 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry r) {
        String dir = Path.of(props.upload().dir()).toAbsolutePath().normalize().toUri().toString();
        r.addResourceHandler("/uploads/**").addResourceLocations(dir.endsWith("/") ? dir : dir + "/");
    }
}
