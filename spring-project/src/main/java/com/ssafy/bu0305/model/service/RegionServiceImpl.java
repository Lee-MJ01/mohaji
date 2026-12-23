package com.ssafy.bu0305.model.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.model.dto.ContentType;
import com.ssafy.bu0305.model.dto.Gugun;
import com.ssafy.bu0305.model.dto.Sido;
import com.ssafy.bu0305.model.mapper.RegionMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
// 조회는 트랜잭션을 열지 않는다 : DB 가 멀면 시작·종료 왕복이 조회보다 오래 걸린다
@Transactional(propagation = Propagation.SUPPORTS, readOnly = true)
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
    public List<Gugun> getAllGuguns() {
        return regionMapper.selectAllGuguns();
    }

    @Override
    public List<ContentType> getContentTypes() {
        return regionMapper.selectContentTypes();
    }
}
