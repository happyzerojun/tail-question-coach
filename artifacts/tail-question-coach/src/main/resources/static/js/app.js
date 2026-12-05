// 1) 출제·채점을 기다리는 화면: 상태가 바뀌면 화면을 새로 고친다.
const waiting = document.querySelector("[data-waiting]");
if (waiting) {
  const stateUrl = location.pathname.replace(/\/$/, "") + "/state";
  const timer = setInterval(async () => {
    try {
      const response = await fetch(stateUrl, { cache: "no-store" });
      if (response.ok && (await response.text()) !== waiting.dataset.waiting) {
        clearInterval(timer);
        location.reload();
      }
    } catch (e) {
      // 일시적인 연결 오류는 다음 주기에 다시 확인한다.
    }
  }, 2000);
}

// 2) 버튼 연타 방지. 서버도 같은 요청을 한 번만 처리하지만, 화면에서도 진행 중임을 보여 준다.
document.querySelectorAll("form[method=post]").forEach((form) => {
  form.addEventListener("submit", (event) => {
    if (form.dataset.sent) {
      event.preventDefault();
      return;
    }
    form.dataset.sent = "1";
    const button = form.querySelector("button[type=submit]");
    if (button) {
      button.setAttribute("aria-disabled", "true");
      button.classList.add("busy");
      if (button.dataset.busy) button.textContent = button.dataset.busy + "…";
    }
  });
});

// 뒤로 가기로 돌아왔을 때 버튼이 잠긴 채 남지 않도록 화면을 새로 받는다.
window.addEventListener("pageshow", (event) => {
  if (event.persisted) location.reload();
});

// 3) 주제 필터는 고르면 바로 적용한다.
document.querySelectorAll("select[data-autosubmit]").forEach((select) => {
  select.addEventListener("change", () => select.form.submit());
});

// 4) 되돌릴 수 없는 작업은 한 번 더 묻는다.
document.querySelectorAll("form[data-confirm]").forEach((form) => {
  form.addEventListener("submit", (event) => {
    if (!window.confirm(form.dataset.confirm)) {
      event.preventDefault();
      event.stopImmediatePropagation();
      delete form.dataset.sent;
    }
  }, true);
});
