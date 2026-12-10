package com.ssafy.bu0305.controller.api;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.BatchStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ssafy.bu0305.auth.LoginAdminArgumentResolver;
import com.ssafy.bu0305.batch.config.BriefingProperties;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingListing;
import com.ssafy.bu0305.batch.pdf.BriefingPdfRenderer;
import com.ssafy.bu0305.batch.pdf.BriefingReportStore;
import com.ssafy.bu0305.batch.scheduler.BriefingLauncher;
import com.ssafy.bu0305.batch.scheduler.BriefingLauncher.Disposition;
import com.ssafy.bu0305.config.AdminInterceptor;
import com.ssafy.bu0305.config.SessionConst;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.exception.ApiExceptionHandler;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.service.AdminLogService;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminBriefingApiTest {

    @TempDir Path directory;

    private final BriefingLauncher launcher = mock(BriefingLauncher.class);
    private final BriefingMapper mapper = mock(BriefingMapper.class);
    private final AdminLogService logs = mock(AdminLogService.class);
    private final LocalDate date = LocalDate.parse("2026-12-10");
    private final String name = BriefingReportStore.fileName(date);
    private final String base = "/api/admin/briefings";
    private final Member admin = new Member();
    private MockMvc mvc;
    private MockHttpSession session;

    @BeforeEach
    void setup() {
        var properties = new BriefingProperties(directory, "", Duration.ZERO);
        var reports = new BriefingReportStore(properties, mock(BriefingPdfRenderer.class));
        var controller = new AdminBriefingRestController(launcher, mapper, reports, logs);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiExceptionHandler())
                .addInterceptors(new AdminInterceptor()).setCustomArgumentResolvers(new LoginAdminArgumentResolver())
                .build();
        session = new MockHttpSession();
        session.setAttribute(SessionConst.LOGIN_ADMIN, admin);
    }

    @Test
    void rejectsAnonymousAndRegularMemberForEachPath() throws Exception {
        for (var auth : List.of(new MockHttpSession(), regularSession())) {
            mvc.perform(post(base + "/run").session(auth)).andExpect(status().isUnauthorized());
            mvc.perform(get(base).session(auth)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("관리자 로그인이 필요해요."));
            mvc.perform(get(base + "/4/pdf").session(auth)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(launcher, mapper, logs);
    }

    @Test
    void auditedStartsAndRestartsReturnAcceptedAndCompletedReturnsExistingId() throws Exception {
        var response = new BriefingLauncher.Result(date, 8, BatchStatus.STARTING, Disposition.STARTED);
        var resumed = new BriefingLauncher.Result(date, 9, BatchStatus.STARTING, Disposition.RESTARTED);
        var completed = new BriefingLauncher.Result(date, 9, BatchStatus.COMPLETED, Disposition.ALREADY_COMPLETED);
        when(launcher.launch(isNull(), any())).thenAnswer(call -> audited(call.getArgument(1), response));
        doAnswer(call -> audited(call.getArgument(1), resumed))
                .doAnswer(call -> audited(call.getArgument(1), completed))
                .when(launcher).launch(eq(date.toString()), any());
        mvc.perform(post(base + "/run").session(session)).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.executionId").value(8)).andExpect(jsonPath("$.status").value("STARTING"))
                .andExpect(jsonPath("$.disposition").value("STARTED"));
        mvc.perform(post(base + "/run").param("reportDate", date.toString()).session(session))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.disposition").value("RESTARTED"));
        mvc.perform(post(base + "/run").param("reportDate", date.toString()).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reportDate").value(date.toString()))
                .andExpect(jsonPath("$.executionId").value(9)).andExpect(jsonPath("$.disposition").value("ALREADY_COMPLETED"));
        verify(logs, times(3)).record(eq(admin), eq("BRIEFING_RUN"), eq("BRIEFING"), eq(date), contains("실행 요청"));
    }

    @Test
    void invalidAndRunningRequestsReturnExpectedErrors() throws Exception {
        when(launcher.launch(eq("bad"), any())).thenThrow(ApiException.badRequest("발행일 오류"));
        when(launcher.launch(isNull(), any())).thenThrow(ApiException.conflict("실행 중"));
        mvc.perform(post(base + "/run").param("reportDate", "bad").session(session))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("발행일 오류"));
        mvc.perform(post(base + "/run").session(session)).andExpect(status().isConflict());
        verifyNoInteractions(logs);
    }

    @Test
    void listsBeforeHeaderCreationAndClampsPaging() throws Exception {
        when(mapper.countListings()).thenReturn(53);
        when(mapper.list(0, 50)).thenReturn(List.of(new BriefingListing(null, date, 8, "STARTING", 0, 0, 0, 0, null, null)));
        mvc.perform(get(base).param("page", "0").param("size", "51").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].briefingId").isEmpty())
                .andExpect(jsonPath("$.items[0].pdfAvailable").value(false))
                .andExpect(jsonPath("$.items[0].executionId").value(8))
                .andExpect(jsonPath("$.total").value(53)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(50));
        verify(logs).record(admin, "BRIEFING_LIST", "BRIEFING", null, "브리핑 목록 조회: 1페이지, 1건");
    }

    @Test
    void downloadsOnlyTheFileMatchingPublishedMetadataAndAuditsSuccess() throws Exception {
        byte[] content = "%PDF-1.4 mock".getBytes(StandardCharsets.UTF_8);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        Files.write(directory.resolve(name), content);
        when(mapper.findListing(4)).thenReturn(listing("COMPLETED", name, digest));
        mvc.perform(get(base + "/4/pdf").session(session)).andExpect(status().isOk())
                .andExpect(content().bytes(content))
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + name + "\""))
                .andExpect(header().string("Content-Length", Integer.toString(content.length)))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(logs).record(admin, "BRIEFING_DOWNLOAD", "BRIEFING", 4L, "브리핑 PDF 내려받기");
    }

    @Test
    void missingPendingLostAndDamagedReportsAreDistinguished() throws Exception {
        when(mapper.findListing(3)).thenReturn(listing("STARTED", null, null));
        when(mapper.findListing(4)).thenReturn(listing("COMPLETED", name, "published"));
        when(mapper.findListing(5)).thenReturn(listing("COMPLETED", "../report.pdf", "published"));
        mvc.perform(get(base + "/2/pdf").session(session)).andExpect(status().isNotFound());
        mvc.perform(get(base + "/3/pdf").session(session)).andExpect(status().isConflict());
        mvc.perform(get(base + "/4/pdf").session(session)).andExpect(status().isNotFound());
        Files.writeString(directory.resolve(name), "corrupt input");
        mvc.perform(get(base + "/4/pdf").session(session)).andExpect(status().isInternalServerError());
        mvc.perform(get(base + "/5/pdf").session(session)).andExpect(status().isInternalServerError());
        verifyNoInteractions(logs);
    }

    @Test
    void rejectsSymbolicLinkOrNonRegularFile() throws Exception {
        var target = Files.writeString(directory.resolve("elsewhere.pdf"), "content");
        try {
            Files.createSymbolicLink(directory.resolve(name), target);
        } catch (UnsupportedOperationException | java.io.IOException e) {
            Files.createDirectory(directory.resolve(name));
        }
        when(mapper.findListing(4)).thenReturn(listing("COMPLETED", name, "published"));
        mvc.perform(get(base + "/4/pdf").session(session)).andExpect(status().isInternalServerError());
        verifyNoInteractions(logs);
    }

    private BriefingLauncher.Result audited(Consumer<LocalDate> audit, BriefingLauncher.Result result) {
        audit.accept(date);
        return result;
    }

    private BriefingListing listing(String status, String file, String hash) {
        return new BriefingListing(4L, date, 8, status, 1, 1, 0, 0, file, hash);
    }

    private MockHttpSession regularSession() {
        var regular = new MockHttpSession();
        regular.setAttribute(SessionConst.LOGIN_MEMBER, new Member());
        return regular;
    }
}
