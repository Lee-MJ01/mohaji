package com.ssafy.bu0305.controller;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;

import tools.jackson.databind.json.JsonMapper;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

/** 없는 화면을 Vue 에서 그리면서 HTTP 404 상태를 유지한다. */
@Component
public class SpaNotFoundView implements ErrorViewResolver {

    private static final Set<String> RESERVED = Set.of("uploads", "assets", "sample");
    private final List<Resource> indexes;
    private final JsonMapper json;

    public SpaNotFoundView(JsonMapper json, WebProperties web, ResourceLoader loader) {
        this.json = json;
        // 개발 때는 ../frontend/dist, 배포 때는 jar 안의 static 처럼 실제 정적 파일 위치를 그대로 따른다
        indexes = Arrays.stream(web.getResources().getStaticLocations())
                .map(location -> loader.getResource(location + (location.endsWith("/") ? "" : "/") + "index.html"))
                .toList();
    }

    @Override
    public ModelAndView resolveErrorView(HttpServletRequest request, HttpStatus status, Map<String, Object> model) {
        if (status != HttpStatus.NOT_FOUND || !"GET".equals(request.getMethod())
                || !(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri)) {
            return null;
        }
        String path = uri.substring(request.getContextPath().length());
        String[] segments = path.split("/");
        if (segments.length < 2) {
            return null;
        }
        if ("api".equals(segments[1])) {
            return notFound((attributes, req, res) -> {
                res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                json.writeValue(res.getOutputStream(), model);
            });
        }
        if (RESERVED.contains(segments[1]) || segments[segments.length - 1].contains(".")) {
            return null;
        }
        Resource index = indexes.stream().filter(Resource::exists).findFirst().orElse(null);
        if (index == null) {
            return null;
        }
        return notFound((attributes, req, res) -> {
            res.setContentType("text/html;charset=UTF-8");
            try (var input = index.getInputStream()) {
                input.transferTo(res.getOutputStream());
            }
        });
    }

    private static ModelAndView notFound(View handler) {
        ModelAndView view = new ModelAndView(handler);
        view.setStatus(HttpStatus.NOT_FOUND);
        return view;
    }
}
