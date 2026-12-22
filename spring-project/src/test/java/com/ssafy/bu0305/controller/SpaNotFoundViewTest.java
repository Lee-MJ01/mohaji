package com.ssafy.bu0305.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;

import jakarta.servlet.RequestDispatcher;
import tools.jackson.databind.json.JsonMapper;

class SpaNotFoundViewTest {

    @TempDir
    Path dist;

    @Test
    void 없는_화면은_설정된_폴더의_index_를_보여_주고_API_와_파일은_건드리지_않는다() throws Exception {
        Files.writeString(dist.resolve("index.html"), "<div id=\"app\"></div>");
        WebProperties web = new WebProperties();
        web.getResources().setStaticLocations(new String[] { "classpath:/none/", dist.toUri().toString() });
        SpaNotFoundView view = new SpaNotFoundView(JsonMapper.builder().build(), web, new DefaultResourceLoader());

        assertThat(render(view, "/no-such-page")).contains("id=\"app\"");
        assertThat(render(view, "/api/no-such")).isEqualTo("{\"status\":404}");
        assertThat(view.resolveErrorView(request("/assets/x"), HttpStatus.NOT_FOUND, Map.of())).isNull();
        assertThat(view.resolveErrorView(request("/x.js"), HttpStatus.NOT_FOUND, Map.of())).isNull();
    }

    private static String render(SpaNotFoundView view, String uri) throws Exception {
        MockHttpServletRequest request = request(uri);
        ModelAndView result = view.resolveErrorView(request, HttpStatus.NOT_FOUND, Map.of("status", 404));
        assertThat(result.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        MockHttpServletResponse response = new MockHttpServletResponse();
        result.getView().render(Map.of(), request, response);
        return response.getContentAsString();
    }

    private static MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, uri);
        return request;
    }
}
