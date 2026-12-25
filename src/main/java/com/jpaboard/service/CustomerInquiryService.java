package com.jpaboard.service;

import com.jpaboard.entity.CustomerInquiry;
import com.jpaboard.entity.Member;
import com.jpaboard.repository.CustomerInquiryRepository;
import com.jpaboard.repository.MemberRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class CustomerInquiryService {

    private final CustomerInquiryRepository inquiryRepository;
    private final MemberRepository memberRepository;

    public CustomerInquiry createInquiry(String userId, String category, String title, String content) {
        Member member = memberRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));
        CustomerInquiry inquiry = new CustomerInquiry();
        inquiry.setMember(member);
        inquiry.setCategory(category);
        inquiry.setTitle(title);
        inquiry.setContent(content);
        inquiry.setStatus("PENDING");
        return inquiryRepository.save(inquiry);
    }

    public List<CustomerInquiry> getUserInquiries(String userId) {
        return inquiryRepository.findByMember_UseridOrderByCreatedAtDesc(userId);
    }

    public List<CustomerInquiry> getAllInquiries() {
        return inquiryRepository.findAllByOrderByCreatedAtDesc();
    }

    public CustomerInquiry answerInquiry(Long inquiryId, String answer) {
        CustomerInquiry inquiry = inquiryRepository.findById(inquiryId)
                .orElseThrow(() -> new IllegalArgumentException("문의를 찾을 수 없습니다."));
        inquiry.setAnswer(answer);
        inquiry.setStatus("ANSWERED");
        inquiry.setAnsweredAt(LocalDateTime.now());
        return inquiryRepository.save(inquiry);
    }
}
