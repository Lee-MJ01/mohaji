package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.ssafy.bu0305.model.dto.AdminAccount;
import com.ssafy.bu0305.model.dto.AdminContentRow;
import com.ssafy.bu0305.model.dto.AdminContentSearch;
import com.ssafy.bu0305.model.dto.AdminStats;

@Mapper
public interface AdminMapper {

    /** 대시보드 통계 : 한 번의 쿼리로 테이블별 건수 */
    AdminStats selectStats();

    /** 관리자 계정 목록 (role=ADMIN, 먼저 만든 순) */
    List<AdminAccount> selectAdminAccounts();

    /** 콘텐츠 관리 목록 : cond.type 은 서비스에서 board/comment/hotplace/qna 로 검증한 값만 들어온다 */
    List<AdminContentRow> selectContents(AdminContentSearch cond);

    int countContents(AdminContentSearch cond);
}
