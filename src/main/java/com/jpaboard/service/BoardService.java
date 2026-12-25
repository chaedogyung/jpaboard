package com.jpaboard.service;

import com.jpaboard.dto.SearchDto;
import com.jpaboard.entity.BoardFile;
import com.jpaboard.entity.BoardVO;
import com.jpaboard.entity.QBoardFile;
import com.jpaboard.entity.QBoardVO;
import com.jpaboard.repository.BoardFileRepository;
import com.jpaboard.repository.BoardRepository;
import com.querydsl.core.Tuple;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.querydsl.jpa.impl.JPAUpdateClause;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

import static com.jpaboard.entity.QBoardFile.boardFile;

@Service
@Transactional
@RequiredArgsConstructor
public class BoardService {

    private final BoardRepository boardRepository;
    private final BoardFileRepository boardFileRepository;
    private final FileStorageService fileStorageService;
    private final JPAQueryFactory queryFactory;
    private final EntityManager em;

    private static final long MAX_BOARD_FILE_SIZE = 20L * 1024 * 1024;

    public BoardVO saveBoard(BoardVO boardVO, MultipartFile[] files, String authenticatedWriter) {
        boardVO.setWriter(authenticatedWriter);
        BoardVO saveBoard = boardRepository.save(boardVO);

        if (files != null && files.length > 0) {
            for (MultipartFile file : files) {
                if (file != null && !file.isEmpty()) {
                    try {
                        String storedFileName = fileStorageService.storeFile(
                                file, "board", FileStorageService.BOARD_EXTENSIONS, MAX_BOARD_FILE_SIZE);
                        BoardFile bf = new BoardFile();
                        bf.setBno(saveBoard.getBno());
                        bf.setOrgFileName(file.getOriginalFilename());
                        bf.setStoredFileName(storedFileName);
                        bf.setFileSize(file.getSize());
                        boardFileRepository.save(bf);
                    } catch (IOException e) {
                        throw new RuntimeException("파일 저장 중 오류 발생: " + e.getMessage(), e);
                    }
                }
            }
        }
        return saveBoard;
    }

    public Page<BoardVO> boardList(Pageable pageable, SearchDto searchDto) {
        return boardRepository.searchBoards(searchDto, pageable);
    }

    public BoardVO read(Long bno) {
        BoardVO boardVO = boardRepository.findById(bno)
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다. bno: " + bno));
        boardVO.increaseHit();
        return boardVO;
    }

    public List<BoardFile> findFilesByBno(Long bno) {
        return boardFileRepository.findByBno(bno);
    }

    public BoardVO readWithFiles(Long bno) {
        QBoardVO board = QBoardVO.boardVO;
        QBoardFile file = boardFile;

        List<Tuple> results = queryFactory
                .select(board, file)
                .from(board)
                .leftJoin(board.files, file).fetchJoin()
                .where(board.bno.eq(bno))
                .fetch();

        if (results.isEmpty()) {
            throw new IllegalArgumentException("게시글을 찾을 수 없습니다. bno: " + bno);
        }

        return results.get(0).get(board);
    }

    public void boardUpdate(@Valid BoardVO boardVO, MultipartFile[] files,
                            List<String> fileNoList, List<String> delGbList,
                            String currentUserId, String currentUserEmail, boolean isAdmin) {
        BoardVO existing = boardRepository.findById(boardVO.getBno())
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다."));

        if (!isAdmin && !existing.getWriter().equals(currentUserId) && !existing.getWriter().equals(currentUserEmail)) {
            throw new AccessDeniedException("본인의 게시글만 수정할 수 있습니다.");
        }

        QBoardVO board = QBoardVO.boardVO;
        QBoardFile qBoardFile = QBoardFile.boardFile;
        new JPAUpdateClause(em, board)
                .set(board.title, boardVO.getTitle())
                .set(board.content, boardVO.getContent())
                .set(board.updateRegDate, LocalDateTime.now())
                .where(board.bno.eq(boardVO.getBno()))
                .execute();

        if (fileNoList != null && delGbList != null) {
            int count = Math.min(fileNoList.size(), delGbList.size());
            for (int i = 0; i < count; i++) {
                new JPAUpdateClause(em, qBoardFile)
                        .set(qBoardFile.delGb, delGbList.get(i))
                        .where(qBoardFile.fileNo.eq(Long.valueOf(fileNoList.get(i)))
                                .and(qBoardFile.bno.eq(boardVO.getBno())))
                        .execute();
            }
        }

        if (files != null) {
            for (MultipartFile file : files) {
                if (file != null && !file.isEmpty()) {
                    try {
                        String storedFileName = fileStorageService.storeFile(
                                file, "board", FileStorageService.BOARD_EXTENSIONS, MAX_BOARD_FILE_SIZE);
                        BoardFile bf = new BoardFile();
                        bf.setBno(boardVO.getBno());
                        bf.setOrgFileName(file.getOriginalFilename());
                        bf.setStoredFileName(storedFileName);
                        bf.setFileSize(file.getSize());
                        boardFileRepository.save(bf);
                    } catch (IOException e) {
                        throw new RuntimeException("파일 저장 중 오류 발생: " + e.getMessage(), e);
                    }
                }
            }
        }
    }

    public void deleteBoard(Long bno, String currentUserId, String currentUserEmail, boolean isAdmin) {
        BoardVO existing = boardRepository.findById(bno)
                .orElseThrow(() -> new IllegalArgumentException("게시글을 찾을 수 없습니다."));
        if (!isAdmin && !existing.getWriter().equals(currentUserId) && !existing.getWriter().equals(currentUserEmail)) {
            throw new AccessDeniedException("본인의 게시글만 삭제할 수 있습니다.");
        }
        boardRepository.delete(existing);
    }
}
