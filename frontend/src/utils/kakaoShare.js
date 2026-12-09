/**
 * 카카오 JavaScript SDK 동적 로딩 및 카카오톡 일정 공유 (F1 · D4).
 * 서버 공개 설정 API(/api/config/public)에 kakaoJsKey가 있을 때만 공식 CDN 스크립트를 불러온다.
 */

export const KAKAO_SDK = {
  url: 'https://t1.kakaocdn.net/kakao_js_sdk/2.7.9/kakao.min.js',
  integrity: 'sha384-JpLApTkB8lPskhVMhT+m5Ln8aHlnS0bsIexhaak0jOhAkMYedQoVghPfSpjNi9K1',
  crossOrigin: 'anonymous',
};

let sdkPromise = null;

export function loadKakaoSdk(jsKey) {
  if (!jsKey || typeof window === 'undefined' || typeof document === 'undefined') {
    return Promise.resolve(null);
  }
  const initAndReturn = () => {
    const kakao = window.Kakao;
    if (!kakao) return null;
    if (!kakao.isInitialized()) kakao.init(jsKey);
    return kakao;
  };
  if (window.Kakao) return Promise.resolve(initAndReturn());
  if (sdkPromise) return sdkPromise;

  sdkPromise = new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${KAKAO_SDK.url}"]`);
    if (existing) {
      existing.addEventListener('load', () => resolve(initAndReturn()), { once: true });
      existing.addEventListener('error', () => { sdkPromise = null; reject(new Error('카카오 공유 도구를 불러오지 못했어요.')); }, { once: true });
      return;
    }
    const script = document.createElement('script');
    script.src = KAKAO_SDK.url;
    script.setAttribute('integrity', KAKAO_SDK.integrity);
    script.setAttribute('crossorigin', KAKAO_SDK.crossOrigin);
    script.async = true;
    script.onload = () => resolve(initAndReturn());
    script.onerror = () => {
      sdkPromise = null;
      reject(new Error('카카오 공유 도구를 불러오지 못했어요.'));
    };
    document.head.appendChild(script);
  });
  return sdkPromise;
}

export async function sharePlanKakao(jsKey, { title, description, url, imageUrl }) {
  const kakao = await loadKakaoSdk(jsKey);
  if (!kakao?.Share?.sendDefault) {
    throw new Error('카카오톡 공유를 준비하지 못했어요.');
  }
  const link = { mobileWebUrl: url, webUrl: url };
  const hasHttpImage = typeof imageUrl === 'string' && /^https?:\/\//i.test(imageUrl);
  if (hasHttpImage) {
    kakao.Share.sendDefault({
      objectType: 'feed',
      content: {
        title: title || 'EnjoyTrip 여행 계획',
        description: description || '함께 여행 일정을 확인해 보세요.',
        imageUrl,
        link,
      },
      buttons: [{ title: '일정 보기', link }],
    });
  } else {
    kakao.Share.sendDefault({
      objectType: 'text',
      text: [title || 'EnjoyTrip 여행 계획', description].filter(Boolean).join('\n'),
      link,
      buttonTitle: '일정 보기',
    });
  }
}

export function resetKakaoSdkForTest() {
  sdkPromise = null;
}
