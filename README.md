# AI Interview Coach (Spring Boot + Vertex AI Gemini + Cloud Datastore)

This is a full-stack Java 21 Spring Boot application built with **Spring Security**, **Spring AI** (Google Vertex AI Gemini), and **Spring Data Cloud Datastore**.

> **Deployment Architecture Note:** This project uses `run.sh` (Cloud Build + Cloud Run) for deployment rather than `mvn appengine:deploy` or `app.yaml`.

---

## Features

* **Authentication & Registration (`/register.html`, `/login.html`, `POST /logout`):**
  * Username and password registration with server-side validation and **BCrypt** password hashing (`User` entity in Cloud Datastore).
  * Stateful HTTP session authentication with **Spring Security**, **CSRF** protection (`XSRF-TOKEN` cookie + `X-XSRF-TOKEN` / `_csrf`), and automatic redirects to `/login.html` for unauthenticated HTML page requests (`401 Unauthorized` for API endpoints).
* **Self-Service User Profile (`/profile.html` $\rightarrow$ `/api/profile`):**
  * View and edit the authenticated user's **First Name**, **Last Name**, and **Email** in Cloud Datastore.
  * No public user listing or cross-user access.
* **AI Interview Coach (`/` & `/interview.html` $\rightarrow$ `/api/interviews/**`):**
  * Enter any **Job Title** and optional **Interview Type** (`GENERAL`, `BEHAVIORAL`, `TECHNICAL`, `MIXED`).
  * Generates **exactly 5** tailored interview questions using the Vertex AI Gemini `ChatModel`.
  * Accepts text answers for all 5 questions, evaluates them with AI coaching feedback and a **Practice Score (for practice only)**, and saves the completed `InterviewSession` (role, type, 5 questions, 5 answers, per-question feedback, overall feedback, practice score, timestamp) under the authenticated user in Cloud Datastore.
  * Displays the user's own past interview sessions and full session details (strictly scoped by ownership).
* **Protected Travel Planner (`/travel.html` $\rightarrow$ `/ai/plan`, `/ai/chat`):**
  * Preserved behind authentication and CSRF protection as a secondary page linked from the navigation bar.

---

## Prerequisites

* **Java 21**
* **Google Cloud SDK (`gcloud`)** authenticated with Application Default Credentials for local Vertex AI Gemini and Cloud Datastore access:
  ```bash
  gcloud auth application-default login
  ```
* Required GCP APIs enabled on your project (`aiplatform.googleapis.com`, `datastore.googleapis.com`). You can enable them and sync `src/main/resources/application.properties` with:
  ```bash
  ./run.sh --apis-only
  ```

---

## Running Locally & Testing

### 1. Run Unit & Security Tests (No GCP credentials required)

The test suite mocks `ChatModel`, `UserRepository`, and `InterviewSessionRepository` so all authentication, CSRF, ownership isolation, profile, and interview persistence tests run offline:

```bash
./mvnw test
```

To also run the SpotBugs static analysis check:

```bash
./mvnw compile spotbugs:check
```

### 2. Start the Local Server

```bash
./mvnw spring-boot:run
```

*(On Windows PowerShell / CMD, run `.\mvnw.cmd spring-boot:run`.)*

---

## Demo Walkthrough

1. Open `http://localhost:8080/` in your browser — unauthenticated requests automatically redirect to `http://localhost:8080/login.html`.
2. Click **Create an account** (`/register.html`), register a username and password (minimum 8 characters), and sign in at `/login.html`.
3. You will land on **AI Interview Coach** (`/interview.html` / `/`).
4. Visit **Profile** (`/profile.html`), click **Edit Profile** if needed, enter **First Name**, **Last Name**, and **Email**, and click **Save Profile** to persist your details to Cloud Datastore.
5. Return to **Interview Practice** (`/interview.html`):
   * Enter a **Job Title** (for example, `Java Backend Developer`) and optionally choose an **Interview Type** (`General`, `Behavioral`, `Technical`, or `Mixed`).
   * Click **Generate 5 Questions** to call Vertex AI Gemini.
   * Enter your text answers for all 5 questions and click **Submit Answers & Save Coaching Session**.
   * Review your **Practice Score (for practice only)**, overall coaching summary, and question-by-question feedback.
   * Click **View Details** on any session in **Past Sessions** to reload saved questions, answers, feedback, score, and timestamp from Cloud Datastore.
6. Optionally open **Travel Planner** (`/travel.html`) to test the protected travel assistant, and click **Logout** in the header when finished.

---

## Project Configuration Files

* **`pom.xml`**: Spring Boot 4.1.0 with `spring-boot-starter-security`, `spring-ai-starter-model-google-genai`, `spring-cloud-gcp-starter-data-datastore`, and `spotbugs-maven-plugin`.
* **`src/main/resources/application.properties`**: Google Cloud project ID, region (`global`), and Vertex AI Gemini model (`gemini-3.8-flash`) configuration.
* **`run.sh`**: Local API enablement (`./run.sh --apis-only`) and Cloud Run deployment script.
