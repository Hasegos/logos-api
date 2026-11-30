/**
 * 홈페이지의 API 키 발급 버튼과 복사 버튼에 각각 이벤트 리스너를 연결합니다.
 */
document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('generate-key-btn').addEventListener('click', generateKey);
    document.getElementById('copy-key-btn').addEventListener('click', copyToClipboard);
});

/**
 * 서버에 새 API 키 발급을 요청하고, 성공 시 발급된 키를 화면에 표시합니다.
 * 성공이 아닌 응답은 키 칸에 넣지 않고 알림창으로 이유를 보여줍니다.
 *
 * @returns {void}
 */
function generateKey() {
    fetch('/api/key/generate', { method: 'POST' })
        .then(response => response.text().then(body => {
            if (!response.ok) {
                alert('발급 실패: ' + failureMessage(response.status, body));
                return;
            }
            const container = document.getElementById('key-container');
            const keyElement = document.getElementById('api-key');
            keyElement.innerText = body;
            container.style.display = 'block';
            document.getElementById('copy-msg').style.display = 'none';
        }))
        .catch(() => alert('발급 실패: 서버에 연결하지 못했습니다. 네트워크를 확인해 주세요.'));
}

/**
 * 발급에 실패한 응답에서 사용자에게 보여줄 안내 문구를 정합니다.
 * 서버가 보낸 JSON의 message를 우선 쓰고, JSON이 아니면 상태 코드로 판단합니다.
 *
 * @param status HTTP 상태 코드
 * @param body 응답 본문
 * @returns {string} 안내 문구
 */
function failureMessage(status, body) {
    try {
        const message = JSON.parse(body).message;
        if (message) {
            return message;
        }
    } catch (e) {
        console.warn('[home] JSON이 아닌 오류 응답', status);
    }
    return status >= 502
        ? '지금은 서버가 꺼져 있어 키를 발급할 수 없습니다. 운영시간은 08:00 ~ 22:00(KST)이며 달라질 수 있습니다.'
        : '지금은 키를 발급할 수 없습니다. 잠시 후 다시 시도해 주세요.';
}

/**
 * 현재 화면에 표시된 API 키를 클립보드에 복사하고, 복사 완료 메시지를 표시합니다.
 *
 * @returns {void}
 */
function copyToClipboard() {
    const keyText = document.getElementById('api-key').innerText;
    navigator.clipboard.writeText(keyText).then(() => {
        document.getElementById('copy-msg').style.display = 'block';
    });
}