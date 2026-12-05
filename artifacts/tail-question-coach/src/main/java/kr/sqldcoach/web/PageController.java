package kr.sqldcoach.web;

import java.util.UUID;
import kr.sqldcoach.service.ViewService;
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

    public PageController(ViewService views) {
        this.views = views;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("groups", views.subjectGroups());
        model.addAttribute("unfinished", views.unfinishedQuestion());
        model.addAttribute("active", "home");
        return "home";
    }

    @GetMapping("/topics/{id}")
    public String topic(@PathVariable Long id, Model model) {
        model.addAttribute("stat", views.topicStat(id));
        model.addAttribute("recent", views.recentQuestions(id));
        model.addAttribute("requestKey", UUID.randomUUID().toString());
        model.addAttribute("active", "home");
        return "topic";
    }

    @GetMapping("/questions/{id}")
    public String question(@PathVariable Long id, Model model) {
        model.addAttribute("page", views.questionPage(id));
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
    public String notes(@RequestParam(required = false) Long topicId, Model model) {
        model.addAttribute("notes", views.wrongNotes(topicId));
        model.addAttribute("stats", views.topicStats());
        model.addAttribute("topicId", topicId);
        model.addAttribute("active", "notes");
        return "notes";
    }

    @GetMapping("/notes/{questionId}")
    public String note(@PathVariable Long questionId, Model model) {
        model.addAttribute("note", views.noteDetail(questionId));
        model.addAttribute("active", "notes");
        return "note";
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("groups", views.subjectGroups());
        model.addAttribute("active", "dashboard");
        return "dashboard";
    }

    @GetMapping("/review")
    public String review(Model model) {
        model.addAttribute("due", views.dueReviews());
        model.addAttribute("upcoming", views.upcomingReviews());
        model.addAttribute("today", views.today());
        model.addAttribute("active", "review");
        return "review";
    }
}
