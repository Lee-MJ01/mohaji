package com.ssafy.bu0305.controller.api;

import java.util.Map;
import org.springframework.web.bind.annotation.*;
import com.ssafy.bu0305.auth.LoginMember;
import com.ssafy.bu0305.model.dto.Member;
import com.ssafy.bu0305.room.RoomProposals;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/rooms/{id}")
@RequiredArgsConstructor
public class RoomProposalController {
    private final RoomProposals proposals;
    private final com.ssafy.bu0305.ai.chat.ConversationService conversations;
    public record Choice(int proposalId) {}
    public record Create(String title,Integer planId,String draftId) {}

    @GetMapping("/proposals")
    public RoomProposals.Board board(@PathVariable String id, @LoginMember Member me) {
        return proposals.board(id, me);
    }

    @PostMapping("/proposals")
    public Map<String,Integer> create(@PathVariable String id, @LoginMember Member me, @RequestBody Create request) {
        if (request.planId()!=null && request.draftId()!=null)
            throw com.ssafy.bu0305.exception.ApiException.badRequest("계획이나 AI 초안 중 하나만 선택해 주세요.");
        var draft = request.draftId()==null ? null : conversations.getDraft(me,null,request.draftId());
        return Map.of("proposalId", proposals.create(id, me, request.title(), request.planId(), draft));
    }

    @DeleteMapping("/proposals/{pid}")
    public void remove(@PathVariable String id,@PathVariable int pid,@LoginMember Member me) {
        proposals.remove(id,me,pid);
    }

    @GetMapping("/proposals/{pid}")
    public Map<String,Object> snapshot(@PathVariable String id, @PathVariable int pid, @LoginMember Member me) {
        return proposals.snapshot(id, me, pid);
    }

    @PostMapping("/proposals/{pid}/ops")
    public Map<String,Object> edit(@PathVariable String id, @PathVariable int pid, @LoginMember Member me,
            @RequestBody RoomProposals.Edit edit) {
        return proposals.edit(id, me, pid, edit);
    }

    @PutMapping("/proposals/{pid}/cost")
    public void cost(@PathVariable String id, @PathVariable int pid, @LoginMember Member me,
            @RequestBody RoomProposals.Cost request) {
        proposals.saveCost(id, me, pid, request);
    }

    @PutMapping("/vote")
    public void vote(@PathVariable String id, @LoginMember Member me, @RequestBody Choice request) {
        proposals.vote(id, me, request.proposalId());
    }

    @DeleteMapping("/vote")
    public void unvote(@PathVariable String id, @LoginMember Member me) {
        proposals.unvote(id, me);
    }

    @PostMapping("/confirm")
    public void confirm(@PathVariable String id, @LoginMember Member me, @RequestBody Choice request) {
        proposals.confirm(id, me, request.proposalId());
    }

    @DeleteMapping("/confirm")
    public void reopen(@PathVariable String id, @LoginMember Member me) {
        proposals.reopen(id, me);
    }

    @PostMapping("/takeaway")
    public Map<String,Integer> take(@PathVariable String id, @LoginMember Member me) {
        return Map.of("planId", proposals.take(id, me));
    }
}
