package com.ssafy.bu0305.model.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Member;

@Mapper
public interface MemberMapper {

    int insert(Member member);

    /** 비밀번호 해시를 포함한 회원 정보 (로그인 검증용) */
    Member selectById(String userId);

    /** 비밀번호 해시만 (비밀번호 변경 시 현재 비밀번호 확인용. 회원이 없으면 null) */
    String selectPasswordHash(String userId);

    int countById(String userId);

    int countByEmail(@Param("emailId") String emailId, @Param("emailDomain") String emailDomain);

    /** 이름, 이메일, 관심 지역 수정 (userPw 가 null 이 아니면 비밀번호도 변경) */
    int update(Member member);

    int delete(String userId);

    /** 아이디 찾기 : 이름 + 이메일 */
    String findUserId(Member member);

    /** 비밀번호 찾기 : 아이디 + 이름 + 이메일이 모두 일치하는 회원 수 */
    int countForPasswordReset(Member member);

    int updatePassword(@Param("userId") String userId, @Param("userPw") String userPw);
}
