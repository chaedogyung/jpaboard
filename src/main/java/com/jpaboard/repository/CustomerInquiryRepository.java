package com.jpaboard.repository;

import com.jpaboard.entity.CustomerInquiry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerInquiryRepository extends JpaRepository<CustomerInquiry, Long> {
    List<CustomerInquiry> findByMember_UseridOrderByCreatedAtDesc(String userid);
    List<CustomerInquiry> findAllByOrderByCreatedAtDesc();
}
