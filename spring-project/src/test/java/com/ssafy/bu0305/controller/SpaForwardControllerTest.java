package com.ssafy.bu0305.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;

/** 프론트 라우터에 화면 주소를 추가하고 여기 목록에 빠뜨리면 새로고침·직접 접속이 404 가 된다. */
class SpaForwardControllerTest {

    private static final Path ROUTER = Path.of("..", "frontend", "src", "router", "index.js");

    @Test
    void everyTopLevelFrontendRouteIsForwardedToIndexHtml() throws Exception {
        assumeTrue(Files.exists(ROUTER), "frontend 소스가 없는 환경에서는 건너뛴다");

        Set<String> mapped = Arrays.stream(SpaForwardController.class.getMethod("spa", jakarta.servlet.http.HttpServletResponse.class)
                .getAnnotation(GetMapping.class).value())
                .collect(Collectors.toSet());

        Matcher m = Pattern.compile("path:\\s*'(/[a-z-]*)").matcher(Files.readString(ROUTER));
        Set<String> missing = new TreeSet<>();
        while (m.find()) {
            String top = m.group(1);
            if (top.equals("/")) continue;
            if (mapped.stream().noneMatch(path -> path.equals(top) || path.startsWith(top + "/"))) {
                missing.add(top);
            }
        }
        assertThat(missing).as("SpaForwardController 에 빠진 화면 주소").isEmpty();
    }
}
