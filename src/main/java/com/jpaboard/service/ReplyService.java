package com.jpaboard.service;

import com.jpaboard.dto.MpReplyDto;
import com.jpaboard.entity.BoardVO;
import com.jpaboard.entity.MpReply;
import com.jpaboard.repository.BoardRepository;
import com.jpaboard.repository.ReplyRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class ReplyService {
    private final ReplyRepository replyRepository;
    private final BoardRepository boardRepository;

    public MpReply saveReply(Long bno, String authenticatedWriter, String reContent) {
        if (reContent == null || reContent.trim().isEmpty()) {
            throw new IllegalArgumentException("댓글 내용을 입력해주세요.");
        }
        BoardVO boardVO = boardRepository.findByBno(bno);
        if (boardVO == null) {
            throw new IllegalArgumentException("게시글을 찾을 수 없습니다.");
        }
        MpReply reply = new MpReply();
        reply.setReContent(reContent.trim());
        reply.setReWriter(authenticatedWriter);
        reply.setBoardVO(boardVO);
        return replyRepository.save(reply);
    }

    public List<MpReply> getRepliesByBoard(BoardVO boardVO) {
        return replyRepository.findByBoardVO_Bno(boardVO.getBno());
    }

    public void updateReply(Long reRno, String reContent, String currentUserEmail, String currentUserId, boolean isAdmin) {
        MpReply existingReply = replyRepository.findById(reRno)
                .orElseThrow(() -> new IllegalArgumentException("해당 댓글이 존재하지 않습니다."));
        if (!isAdmin && !existingReply.getReWriter().equals(currentUserEmail) && !existingReply.getReWriter().equals(currentUserId)) {
            throw new AccessDeniedException("본인의 댓글만 수정할 수 있습니다.");
        }
        existingReply.setReContent(reContent.trim());
        replyRepository.save(existingReply);
    }

    public void deleteReply(Long reRno, String currentUserEmail, String currentUserId, boolean isAdmin) {
        MpReply existingReply = replyRepository.findById(reRno)
                .orElseThrow(() -> new IllegalArgumentException("해당 댓글이 존재하지 않습니다."));
        if (!isAdmin && !existingReply.getReWriter().equals(currentUserEmail) && !existingReply.getReWriter().equals(currentUserId)) {
            throw new AccessDeniedException("본인의 댓글만 삭제할 수 있습니다.");
        }
        replyRepository.delete(existingReply);
    }

    public ResponseEntity<List<MpReply>> replyReplyWrite(MpReplyDto mpReplyDto, String authenticatedWriter) {
        BoardVO boardVO = boardRepository.findByBno(mpReplyDto.getBno());
        if (boardVO == null) {
            throw new IllegalArgumentException("게시글을 찾을 수 없습니다.");
        }
        MpReply reply = new MpReply();
        reply.setReWriter(authenticatedWriter);
        reply.setReContent(mpReplyDto.getReContent().trim());
        reply.setParentReRno(mpReplyDto.getParentReRno());
        reply.setBoardVO(boardVO);
        replyRepository.save(reply);

        List<MpReply> replies = replyRepository.findByReRnoOrderByReRegDateDesc(reply.getReRno());
        return ResponseEntity.ok(replies);
    }
}
