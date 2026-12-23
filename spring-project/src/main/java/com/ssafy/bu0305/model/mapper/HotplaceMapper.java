package com.ssafy.bu0305.model.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.bu0305.model.dto.Hotplace;
import com.ssafy.bu0305.model.dto.HotplaceSearch;

@Mapper
public interface HotplaceMapper {

    List<Hotplace> selectList(HotplaceSearch cond);

    int count(HotplaceSearch cond);

    /** userId 가 null 이면 liked 는 항상 false */
    Hotplace selectById(@Param("id") int id, @Param("userId") String userId);

    int insert(Hotplace hotplace);

    int update(Hotplace hotplace);

    int delete(int hotplaceId);

    /** 좌표에서 가장 가까운 관광지의 시도 코드 (없으면 null) */
    Integer nearestSido(@Param("lat") double lat, @Param("lng") double lng);

    /** 좋아요 변경 전에 핫플 행을 잠근다 (없으면 null) */
    Integer lockHotplace(int hotplaceId);

    /** 이 회원이 좋아요한 핫플 번호 (잠금 순서를 맞추려고 번호순) */
    List<Integer> selectLikedIds(String userId);

    /** INSERT IGNORE : 새로 눌렀으면 1, 이미 눌렀으면 0 */
    int insertLike(@Param("hotplaceId") int hotplaceId, @Param("userId") String userId);

    int deleteLike(@Param("hotplaceId") int hotplaceId, @Param("userId") String userId);

    int adjustLikeCount(@Param("hotplaceId") int hotplaceId, @Param("delta") int delta);

    int selectLikeCount(int hotplaceId);

    /** 회원 탈퇴 시 지울 사진 경로를 먼저 조회 */
    List<String> selectImagePathsByUser(String userId);

    int countByUser(String userId);

    /** 반경 후보(위경도 박스) 안의 핫플 : 관광지 사진 갤러리·근처 핫플 */
    List<Hotplace> selectNearbyCandidates(@Param("lat") double lat, @Param("lng") double lng,
            @Param("delta") double delta, @Param("size") int size);
}
