package kr.sqldcoach.web;

import kr.sqldcoach.domain.QuestionType;
import kr.sqldcoach.service.CoachService;
import kr.sqldcoach.service.StudyService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 상태를 바꾸는 요청(POST). 모두 접수만 하고 바로 문제 화면으로 돌려보낸다(PRG).
 * Claude 호출은 뒤에서 진행되고, 문제 화면이 상태에 맞는 내용을 보여 준다.
 */
@Controller
public class ActionController {

    private final CoachService coach;
    private final StudyService study;

    public ActionController(CoachService coach, StudyService study) {
        this.coach = coach;
        this.study = study;
    }

    @PostMapping("/topics/{topicId}/questions")
    public String createQuestion(@PathVariable Long topicId,
                                 @RequestParam(required = false) String type,
                                 @RequestParam String requestKey,
                                 RedirectAttributes flash) {
        try {
            Long questionId = coach.requestQuestion(topicId, parseType(type), requestKey);
            return "redirect:/questions/" + questionId;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/topics/" + topicId;
        }
    }

    @PostMapping("/questions/{id}/retry")
    public String retryQuestion(@PathVariable Long id) {
        coach.retryQuestion(id);
        return "redirect:/questions/" + id;
    }

    @PostMapping("/attempts/{id}/answer")
    public String answer(@PathVariable Long id,
                         @RequestParam(required = false) String answer,
                         @RequestParam(required = false) String reason,
                         RedirectAttributes flash) {
        try {
            return "redirect:/questions/" + coach.submitAnswer(id, answer, reason) + "#now";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("draftAnswer", answer);
            flash.addFlashAttribute("draftReason", reason);
            return "redirect:/questions/" + study.getAttempt(id).getQuestion().getId() + "#now";
        }
    }

    @PostMapping("/attempts/{id}/retry")
    public String retryGrading(@PathVariable Long id) {
        return "redirect:/questions/" + coach.retryGrading(id) + "#now";
    }

    @PostMapping("/questions/{id}/review")
    public String startReview(@PathVariable Long id) {
        study.startReviewRound(id);
        return "redirect:/questions/" + id;
    }

    private static QuestionType parseType(String type) {
        if (type == null || type.isBlank() || type.equals("AUTO")) {
            return null;
        }
        try {
            return QuestionType.valueOf(type);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
