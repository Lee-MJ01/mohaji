package com.ssafy.bu0305.room;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.bu0305.room.dto.RoomMember;
import com.ssafy.bu0305.room.dto.RoomRegion;
import com.ssafy.bu0305.room.dto.TripRoom;
import com.ssafy.bu0305.taste.TasteMatch;
import com.ssafy.bu0305.taste.TasteProfile;
import com.ssafy.bu0305.taste.TasteService;

import lombok.RequiredArgsConstructor;

/** 여행방 멤버별 취향·궁합 조회 (성향 탭·AI 브리핑 공용) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoomTasteService {

    private final TripRoomMapper roomMapper;
    private final RoomAccess access;
    private final TasteService tasteService;

    public Map<String, Object> roomTastes(String roomId, String userId) {
        TripRoom room = access.requireMember(roomId, userId);
        TasteMatch.Result match = computeMatch(roomId);
        RoomRegion region = roomMapper.findRoomFirstRegion(roomId, room.getConfirmedProposalId());
        return TasteMatch.toResponse(match, region);
    }

    /** 이미 접근 검사가 끝난 서비스(브리핑 등)가 방 성향 결과를 재사용한다 */
    public TasteMatch.Result computeMatch(String roomId) {
        List<RoomMember> members = roomMapper.listMembers(roomId);
        return computeMatchForMembers(members);
    }

    public TasteMatch.Result computeMatchForMembers(List<RoomMember> members) {
        if (members == null || members.isEmpty()) {
            return TasteMatch.analyze(List.of());
        }
        List<String> ids = members.stream().map(RoomMember::getUserId).toList();
        Map<String, TasteProfile> byUser = new LinkedHashMap<>();
        for (TasteProfile p : tasteService.profiles(ids)) {
            byUser.put(p.userId(), p);
        }
        List<TasteMatch.MemberInput> inputs = new ArrayList<>();
        for (RoomMember m : members) {
            inputs.add(new TasteMatch.MemberInput(m.getUserId(), m.getUserName(), byUser.get(m.getUserId())));
        }
        return TasteMatch.analyze(inputs);
    }
}
