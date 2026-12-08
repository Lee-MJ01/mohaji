package com.ssafy.bu0305.controller.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.service.PopularRegionService;
import com.ssafy.bu0305.model.service.RegionService;

import lombok.RequiredArgsConstructor;

/** 시도 / 구군 / 콘텐츠 유형 코드 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RegionRestController {

    private final RegionService regionService;
    private final PopularRegionService popularRegionService;

    @GetMapping("/regions/popular")
    public List<PopularRegionService.Region> popular(@RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "6") int limit) {
        return popularRegionService.popular(days, limit);
    }

    @GetMapping("/regions/sidos")
    public List<Sido> sidos() {
        return regionService.getSidos();
    }

    @GetMapping("/regions/sidos/{sidoCode}/guguns")
    public List<Gugun> guguns(@PathVariable int sidoCode) {
        return regionService.getGuguns(sidoCode);
    }

    @GetMapping("/content-types")
    public List<ContentType> contentTypes() {
        return regionService.getContentTypes();
    }
}
