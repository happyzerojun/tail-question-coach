package kr.sqldcoach.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * 노트를 검색 단위(조각)로 나눈다.
 * 기본 단위는 문단(빈 줄로 구분)이다. 너무 짧은 문단은 다음 문단과 합치고, 너무 긴 문단은 문장 경계에서 자른다.
 */
public final class Chunker {

    static final int MIN_CHARS = 60;
    static final int MAX_CHARS = 500;

    private Chunker() {
    }

    public static List<String> split(String content) {
        List<String> chunks = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        for (String raw : content.replace("\r\n", "\n").split("\n\\s*\n")) {
            String paragraph = raw.strip();
            if (paragraph.isEmpty()) {
                continue;
            }
            if (pending.length() > 0) {
                pending.append('\n');
            }
            pending.append(paragraph);
            if (pending.length() >= MIN_CHARS) {
                addSplitting(chunks, pending.toString());
                pending.setLength(0);
            }
        }
        if (pending.length() > 0) {
            // 마지막에 남은 짧은 문단은 앞 조각에 붙인다.
            if (!chunks.isEmpty() && chunks.get(chunks.size() - 1).length() + pending.length() < MAX_CHARS) {
                chunks.set(chunks.size() - 1, chunks.get(chunks.size() - 1) + "\n" + pending);
            } else {
                chunks.add(pending.toString());
            }
        }
        return chunks;
    }

    private static void addSplitting(List<String> chunks, String text) {
        while (text.length() > MAX_CHARS) {
            int cut = Math.max(text.lastIndexOf(". ", MAX_CHARS), text.lastIndexOf('\n', MAX_CHARS));
            cut = cut < MAX_CHARS / 2 ? MAX_CHARS : cut + 1;
            chunks.add(text.substring(0, cut).strip());
            text = text.substring(cut).strip();
        }
        if (!text.isEmpty()) {
            chunks.add(text);
        }
    }
}
