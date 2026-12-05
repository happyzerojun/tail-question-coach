package kr.sqldcoach.web;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.service.ViewService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** 화면을 보여 주는 요청(GET) */
@Controller
public class PageController {

    private final ViewService views;
    private final GlobalModel global;

    public PageController(ViewService views, GlobalModel global) {
        this.views = views;
        this.global = global;
    }

    @GetMapping("/")
    public String home(HttpServletRequest request, Model model) {
        Exam exam = GlobalModel.currentExam(request);
        model.addAttribute("groups", views.subjectGroups(exam));
        model.addAttribute("unfinished", views.unfinishedQuestion(exam));
        model.addAttribute("active", "home");
        return "home";
    }

    /** 시험을 바꾼다. 선택은 쿠키에 기억하고 주제 목록으로 돌아간다. */
    @GetMapping("/exam/{name}")
    public ResponseEntity<Void> chooseExam(@PathVariable String name) {
        // 미리보기는 iframe 안에서 열리므로 SameSite=None이어야 쿠키가 저장된다.
        ResponseCookie cookie = ResponseCookie.from(GlobalModel.EXAM_COOKIE, Exam.parse(name).name())
                .path("/").maxAge(Duration.ofDays(365)).sameSite("None").secure(true).httpOnly(true).build();
        return ResponseEntity.status(303)
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .header(HttpHeaders.LOCATION, "/")
                .build();
    }

    @GetMapping("/topics/{id}")
    public String topic(@PathVariable Long id, Model model) {
        ViewService.TopicStat stat = views.topicStat(id);
        global.useExam(model, stat.topic().getExam());
        model.addAttribute("stat", stat);
        model.addAttribute("recent", views.recentQuestions(id));
        model.addAttribute("requestKey", UUID.randomUUID().toString());
        model.addAttribute("active", "home");
        return "topic";
    }

    @GetMapping("/questions/{id}")
    public String question(@PathVariable Long id, Model model) {
        ViewService.QuestionPage page = views.questionPage(id);
        global.useExam(model, page.question().getTopic().getExam());
        model.addAttribute("page", page);
        model.addAttribute("requestKey", UUID.randomUUID().toString());
        model.addAttribute("active", "home");
        return "question";
    }

    /** 대기 화면이 2초마다 불러서, 상태가 바뀌면 화면을 새로 고친다. */
    @GetMapping(value = "/questions/{id}/state", produces = "text/plain")
    @ResponseBody
    public String questionState(@PathVariable Long id) {
        return views.questionPage(id).stateKey();
    }

    @GetMapping("/notes")
    public String notes(@RequestParam(required = false) Long topicId, HttpServletRequest request, Model model) {
        Exam exam = GlobalModel.currentExam(request);
        model.addAttribute("notes", views.wrongNotes(exam, topicId));
        model.addAttribute("stats", views.topicStats(exam));
        model.addAttribute("topicId", topicId);
        model.addAttribute("active", "notes");
        return "notes";
    }

    @GetMapping("/notes/{questionId}")
    public String note(@PathVariable Long questionId, Model model) {
        ViewService.NoteDetail note = views.noteDetail(questionId);
        global.useExam(model, note.question().getTopic().getExam());
        model.addAttribute("note", note);
        model.addAttribute("active", "notes");
        return "note";
    }

    @GetMapping("/dashboard")
    public String dashboard(HttpServletRequest request, Model model) {
        model.addAttribute("groups", views.subjectGroups(GlobalModel.currentExam(request)));
        model.addAttribute("active", "dashboard");
        return "dashboard";
    }

    @GetMapping("/review")
    public String review(HttpServletRequest request, Model model) {
        Exam exam = GlobalModel.currentExam(request);
        model.addAttribute("due", views.dueReviews(exam));
        model.addAttribute("upcoming", views.upcomingReviews(exam));
        model.addAttribute("today", views.today());
        model.addAttribute("active", "review");
        return "review";
    }
}
