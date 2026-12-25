/**
 * NOVA OTT 공통 클라이언트 스크립트 (common/ott-common.js)
 * - CSRF 자동 포함 POST 페이지 이동(ottPost)
 * - CSRF 자동 포함 POST 비동기 요청(ottFetchPost)
 * - 공통 Plyr + HLS.js 플레이어 및 영화관 모드 초기화(initOttPlayer)
 */

function getCsrfInfo() {
    const tokenMeta = document.querySelector('meta[name="_csrf"]');
    const headerMeta = document.querySelector('meta[name="_csrf_header"]');
    return {
        token: tokenMeta ? tokenMeta.content : '',
        header: headerMeta ? headerMeta.content : 'X-CSRF-TOKEN'
    };
}

/**
 * URL 파라미터 노출을 막기 위한 공통 CSRF 포함 POST 페이지 이동 헬퍼
 */
function ottPost(url, params) {
    const form = document.createElement('form');
    form.method = 'POST';
    form.action = url;
    form.style.display = 'none';

    const csrf = getCsrfInfo();
    if (csrf.token) {
        const csrfInput = document.createElement('input');
        csrfInput.type = 'hidden';
        csrfInput.name = '_csrf';
        csrfInput.value = csrf.token;
        form.appendChild(csrfInput);
    }

    if (params) {
        Object.keys(params).forEach(k => {
            if (params[k] !== undefined && params[k] !== null) {
                const input = document.createElement('input');
                input.type = 'hidden';
                input.name = k;
                input.value = params[k];
                form.appendChild(input);
            }
        });
    }

    document.body.appendChild(form);
    form.submit();
    return false;
}

/**
 * 공통 CSRF 포함 POST Fetch 헬퍼
 */
function ottFetchPost(url, params) {
    const csrf = getCsrfInfo();
    const headers = {'Content-Type': 'application/x-www-form-urlencoded'};
    if (csrf.token) {
        headers[csrf.header] = csrf.token;
    }
    return fetch(url, {
        method: 'POST',
        headers,
        body: params ? new URLSearchParams(params) : undefined
    });
}

/**
 * 공통 비디오 플레이어(Plyr + HLS.js + 영화관 모드) 초기화
 */
function initOttPlayer(options) {
    const videoEl = document.querySelector(options.selector);
    if (!videoEl) return null;

    if (options.gridId && options.theaterBtnId) {
        const grid = document.getElementById(options.gridId);
        const btn = document.getElementById(options.theaterBtnId);
        if (grid && btn) {
            btn.addEventListener('click', () => {
                const on = grid.classList.toggle('theater-mode');
                btn.classList.toggle('active', on);
            });
        }
    }

    if (options.useHls && options.hlsUrl) {
        if (window.Hls && Hls.isSupported()) {
            const hlsConfig = {maxBufferLength: 18, maxMaxBufferLength: 30};
            if (options.startPosition && options.startPosition > 3) {
                hlsConfig.startPosition = options.startPosition;
            }
            const hls = new Hls(hlsConfig);
            hls.loadSource(options.hlsUrl);
            hls.attachMedia(videoEl);
        } else if (videoEl.canPlayType('application/vnd.apple.mpegurl')) {
            videoEl.src = options.hlsUrl;
        }
    }

    return new Plyr(options.selector, {
        controls: ['play-large', 'rewind', 'play', 'fast-forward', 'progress', 'current-time', 'duration', 'mute', 'volume', 'captions', 'settings', 'pip', 'fullscreen'],
        settings: ['captions', 'quality', 'speed'],
        speed: {selected: 1, options: [0.5, 0.75, 1, 1.25, 1.5, 2]},
        keyboard: {focused: true, global: false}
    });
}
