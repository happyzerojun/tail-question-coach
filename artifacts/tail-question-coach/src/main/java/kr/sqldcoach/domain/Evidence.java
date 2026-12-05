package kr.sqldcoach.domain;

/**
 * 출제나 채점 프롬프트에 근거로 넣은 개념 노트 조각.
 * 노트를 고쳐 다시 색인하면 조각이 바뀌므로, 그때 쓴 내용을 그대로 복사해 둔다.
 */
public record Evidence(Long noteId, String noteTitle, String topicName, int chunkNo, String text, String method) {
}
