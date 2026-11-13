package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.RegionMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionServiceImpl implements RegionService {

    private final RegionMapper regionMapper;

    @Override
    public List<Sido> getSidos() {
        return regionMapper.selectSidos();
    }

    @Override
    public List<Gugun> getGuguns(int sidoCode) {
        return regionMapper.selectGuguns(sidoCode);
    }

    @Override
    public List<ContentType> getContentTypes() {
        return regionMapper.selectContentTypes();
    }
}
