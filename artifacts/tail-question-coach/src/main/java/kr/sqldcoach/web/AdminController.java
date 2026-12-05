package kr.sqldcoach.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.KnowledgeNote;
import kr.sqldcoach.rag.ChunkStore;
import kr.sqldcoach.rag.EmbeddingClient;
import kr.sqldcoach.rag.EvalService;
import kr.sqldcoach.rag.KnowledgeService;
import kr.sqldcoach.repo.TopicRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 개념 노트 관리와 검색 평가 화면 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final KnowledgeService knowledge;
    private final ChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final EvalService eval;
    private final TopicRepository topics;
    private final GlobalModel global;

    public AdminController(KnowledgeService knowledge, ChunkStore chunks, EmbeddingClient embeddings,
                           EvalService eval, TopicRepository topics, GlobalModel global) {
        this.knowledge = knowledge;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.eval = eval;
        this.topics = topics;
        this.global = global;
    }

    private void status(Model model) {
        model.addAttribute("embeddingAvailable", embeddings.available());
        model.addAttribute("embeddingModel", embeddings.getModel() + " (" + embeddings.getDimensions() + "차원)");
        model.addAttribute("embeddingReason", embeddings.getUnavailableReason());
        model.addAttribute("chunkCount", chunks.count());
        model.addAttribute("embeddedCount", chunks.countEmbedded());
        model.addAttribute("active", "admin");
    }

    @GetMapping("/notes")
    public String notes(HttpServletRequest request, Model model) {
        List<KnowledgeNote> list = knowledge.notes(GlobalModel.currentExam(request));
        model.addAttribute("notes", list);
        status(model);
        return "admin/notes";
    }

    @GetMapping("/notes/new")
    public String newNote(@RequestParam(required = false) Long topicId, HttpServletRequest request, Model model) {
        form(model, GlobalModel.currentExam(request), null, topicId, "", "");
        return "admin/note-form";
    }

    @GetMapping("/notes/{id}")
    public String editNote(@PathVariable Long id, Model model) {
        KnowledgeNote note = knowledge.get(id);
        Exam exam = note.getTopic().getExam();
        global.useExam(model, exam);
        form(model, exam, note, note.getTopic().getId(), note.getTitle(), note.getContent());
        model.addAttribute("chunks", chunks.chunksOf(id));
        return "admin/note-form";
    }

    /** 폼에 채울 값. 검증 오류로 돌아온 경우에는 사용자가 적던 값(draft*)이 이미 들어 있으므로 덮어쓰지 않는다. */
    private void form(Model model, Exam exam, KnowledgeNote note, Long topicId, String title, String content) {
        model.addAttribute("note", note);
        model.addAttribute("topics", topics.findByExamOrderBySubjectAscSortOrderAsc(exam));
        if (!model.containsAttribute("draftTopicId")) {
            model.addAttribute("draftTopicId", topicId);
        }
        if (!model.containsAttribute("draftTitle")) {
            model.addAttribute("draftTitle", title);
            model.addAttribute("draftContent", content);
        }
        status(model);
    }

    @PostMapping({"/notes", "/notes/{id}"})
    public String save(@PathVariable(required = false) Long id, @RequestParam(required = false) Long topicId,
                       @RequestParam String title, @RequestParam String content, RedirectAttributes flash) {
        try {
            Long noteId = knowledge.save(id, topicId, title, content);
            flash.addFlashAttribute("message", "저장하고 다시 색인했습니다.");
            return "redirect:/admin/notes/" + noteId;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("draftTopicId", topicId);
            flash.addFlashAttribute("draftTitle", title);
            flash.addFlashAttribute("draftContent", content);
            return "redirect:/admin/notes/" + (id == null ? "new" : id);
        }
    }

    @PostMapping("/notes/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes flash) {
        knowledge.delete(id);
        flash.addFlashAttribute("message", "노트를 지웠습니다.");
        return "redirect:/admin/notes";
    }

    @PostMapping("/notes/reindex")
    public String reindex(RedirectAttributes flash) {
        KnowledgeService.ReindexResult result = knowledge.reindexAll();
        String summary = "노트 " + result.notes() + "개, 조각 " + result.chunks() + "개를 ";
        if (result.embedded()) {
            flash.addFlashAttribute("message", summary + "벡터와 키워드로 다시 색인했습니다.");
        } else {
            flash.addFlashAttribute("error", summary + "키워드 검색용으로만 색인했습니다. 임베딩 사유: " + result.failure());
        }
        return "redirect:/admin/notes";
    }

    @GetMapping("/eval")
    public String eval(@RequestParam(required = false) String run, Model model) {
        model.addAttribute("itemCount", eval.items().size());
        if (run != null) {
            model.addAttribute("report", eval.run());
        }
        status(model);
        return "admin/eval";
    }
}
