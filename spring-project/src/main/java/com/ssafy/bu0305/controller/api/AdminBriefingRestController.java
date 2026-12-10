package com.ssafy.bu0305.controller.api;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.auth.LoginAdmin;
import com.ssafy.bu0305.batch.dao.BriefingMapper;
import com.ssafy.bu0305.batch.domain.BriefingListing;
import com.ssafy.bu0305.batch.pdf.BriefingReportStore;
import com.ssafy.bu0305.batch.scheduler.BriefingLauncher;
import com.ssafy.bu0305.exception.ApiException;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.model.dto.PageResponse;
import com.ssafy.bu0305.model.service.AdminLogService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/briefings")
@RequiredArgsConstructor
public class AdminBriefingRestController {

    private static final String TARGET = "BRIEFING";

    private final BriefingLauncher launcher;
    private final BriefingMapper mapper;
    private final BriefingReportStore reports;
    private final AdminLogService logs;

    public record ListItem(Long briefingId, LocalDate reportDate, long executionId, String status, int articleCount,
                           int aiCount, int fallbackCount, int failedFeeds, boolean pdfAvailable) { }

    @PostMapping("/run")
    public ResponseEntity<BriefingLauncher.Result> run(@LoginAdmin Member admin,
            @RequestParam(required = false) String reportDate) {
        var result = launcher.launch(reportDate, date -> logs.record(admin, AdminLogService.BRIEFING_RUN,
                TARGET, date, "브리핑 실행 요청: " + date));
        return result.disposition() == BriefingLauncher.Disposition.ALREADY_COMPLETED
                ? ResponseEntity.ok(result) : ResponseEntity.accepted().body(result);
    }

    @GetMapping
    public PageResponse<ListItem> list(@LoginAdmin Member admin, @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        page = Math.max(page, 1);
        size = Math.clamp(size, 1, 50);
        long offset = (page - 1L) * size;
        int total = mapper.countListings();
        List<ListItem> items = offset >= total ? List.of() : mapper.list(offset, size).stream().map(this::item).toList();
        logs.record(admin, AdminLogService.BRIEFING_LIST, TARGET, null,
                "브리핑 목록 조회: " + page + "페이지, " + items.size() + "건");
        return new PageResponse<>(items, total, page, size);
    }

    @GetMapping("/{briefingId}/pdf")
    public ResponseEntity<byte[]> download(@LoginAdmin Member admin, @PathVariable long briefingId) {
        var row = mapper.findListing(briefingId);
        if (row == null) {
            throw ApiException.notFound("브리핑을 찾을 수 없어요.");
        }
        if (!completed(row) || row.pdfName() == null || row.pdfSha256() == null) {
            throw ApiException.conflict("아직 브리핑 PDF가 발행되지 않았어요.");
        }
        byte[] pdf;
        try {
            pdf = reports.download(row.reportDate(), row.pdfName(), row.pdfSha256());
        } catch (NoSuchFileException e) {
            throw ApiException.notFound("브리핑 PDF 파일을 찾을 수 없어요.");
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "브리핑 PDF 파일을 확인해 주세요.");
        }
        logs.record(admin, AdminLogService.BRIEFING_DOWNLOAD, TARGET, briefingId, "브리핑 PDF 내려받기");
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).contentLength(pdf.length)
                .cacheControl(CacheControl.noStore())
                .headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
                        .filename(BriefingReportStore.fileName(row.reportDate())).build()))
                .body(pdf);
    }

    private ListItem item(BriefingListing row) {
        boolean available = completed(row) && reports.available(row.reportDate(), row.pdfName(), row.pdfSha256());
        return new ListItem(row.briefingId(), row.reportDate(), row.executionId(), row.status(), row.articleCount(),
                row.aiCount(), row.fallbackCount(), row.failedFeeds(), available);
    }

    private boolean completed(BriefingListing row) {
        return "COMPLETED".equals(row.status());
    }
}
