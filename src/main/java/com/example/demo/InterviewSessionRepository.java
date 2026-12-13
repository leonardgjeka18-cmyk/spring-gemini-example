package com.example.demo;

import java.util.List;

import com.google.cloud.spring.data.datastore.repository.DatastoreRepository;

public interface InterviewSessionRepository extends DatastoreRepository<InterviewSession, Long> {

	List<InterviewSession> findByUserId(Long userId);
}
