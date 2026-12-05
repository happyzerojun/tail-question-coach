package kr.sqldcoach.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.util.NoSuchElementException;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.service.ViewService;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.util.WebUtils;

/** 모든 화면에 공통으로 필요한 값: 선택한 시험, 시험 목록, 오늘 복습 개수 */
@ControllerAdvice
public class GlobalModel {

    public static final String EXAM_COOKIE = "exam";

    private final ViewService views;

    public GlobalModel(ViewService views) {
        this.views = views;
    }

    /** 선택한 시험은 쿠키에 들어 있다. 없으면 SQLD. */
    public static Exam currentExam(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, EXAM_COOKIE);
        return Exam.parse(cookie == null ? null : cookie.getValue());
    }

    @ModelAttribute
    public void common(HttpServletRequest request, Model model) {
        useExam(model, currentExam(request));
    }

    /** 화면의 시험 표시와 복습 개수를 주어진 시험 기준으로 맞춘다. */
    public void useExam(Model model, Exam exam) {
        model.addAttribute("exam", exam);
        model.addAttribute("exams", Exam.values());
        model.addAttribute("dueCount", views.dueCount(exam));
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(NoSuchElementException e, HttpServletRequest request, Model model) {
        useExam(model, currentExam(request));
        model.addAttribute("message", e.getMessage() != null ? e.getMessage() : "페이지를 찾을 수 없습니다.");
        return "not-found";
    }
}
