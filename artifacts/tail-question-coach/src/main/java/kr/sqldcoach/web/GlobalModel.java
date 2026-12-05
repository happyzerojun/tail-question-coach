package kr.sqldcoach.web;

import java.util.NoSuchElementException;
import kr.sqldcoach.service.ViewService;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice
public class GlobalModel {

    private final ViewService views;

    public GlobalModel(ViewService views) {
        this.views = views;
    }

    /** 상단 메뉴의 '오늘 복습' 개수 */
    @ModelAttribute("dueCount")
    public long dueCount() {
        return views.dueCount();
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(NoSuchElementException e, Model model) {
        model.addAttribute("dueCount", views.dueCount());
        model.addAttribute("message", e.getMessage() != null ? e.getMessage() : "페이지를 찾을 수 없습니다.");
        return "not-found";
    }
}
