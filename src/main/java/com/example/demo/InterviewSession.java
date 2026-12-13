package com.example.demo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.data.annotation.Id;

import com.google.cloud.spring.data.datastore.core.mapping.Entity;
import com.google.cloud.spring.data.datastore.core.mapping.Unindexed;

/**
 * Cloud Datastore entity storing a completed AI Interview Coach practice session
 * owned by an authenticated user.
 */
@Entity(name = "InterviewSession")
public class InterviewSession {

	@Id
	private Long id;

	private Long userId;

	private String jobTitle;

	private String interviewType;

	private Integer overallScore;

	@Unindexed
	private List<String> questions = new ArrayList<>();

	@Unindexed
	private List<String> answers = new ArrayList<>();

	@Unindexed
	private List<String> questionFeedback = new ArrayList<>();

	@Unindexed
	private String overallFeedback;

	private Instant createdAt;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getUserId() {
		return userId;
	}

	public void setUserId(Long userId) {
		this.userId = userId;
	}

	public String getJobTitle() {
		return jobTitle;
	}

	public void setJobTitle(String jobTitle) {
		this.jobTitle = jobTitle;
	}

	public String getInterviewType() {
		return interviewType;
	}

	public void setInterviewType(String interviewType) {
		this.interviewType = interviewType;
	}

	public Integer getOverallScore() {
		return overallScore;
	}

	public void setOverallScore(Integer overallScore) {
		this.overallScore = overallScore;
	}

	public List<String> getQuestions() {
		return Collections.unmodifiableList(new ArrayList<>(this.questions));
	}

	public void setQuestions(List<String> questions) {
		this.questions = questions == null ? new ArrayList<>() : new ArrayList<>(questions);
	}

	public List<String> getAnswers() {
		return Collections.unmodifiableList(new ArrayList<>(this.answers));
	}

	public void setAnswers(List<String> answers) {
		this.answers = answers == null ? new ArrayList<>() : new ArrayList<>(answers);
	}

	public List<String> getQuestionFeedback() {
		return Collections.unmodifiableList(new ArrayList<>(this.questionFeedback));
	}

	public void setQuestionFeedback(List<String> questionFeedback) {
		this.questionFeedback = questionFeedback == null ? new ArrayList<>() : new ArrayList<>(questionFeedback);
	}

	public String getOverallFeedback() {
		return overallFeedback;
	}

	public void setOverallFeedback(String overallFeedback) {
		this.overallFeedback = overallFeedback;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}
}
