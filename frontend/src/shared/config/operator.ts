/** 서비스를 운영하는 사람과 문의 받을 곳. 이용약관과 개인정보 처리방침이 이 값을 쓴다. */
export const OPERATOR = {
  name: '오상우',
  // 운영자가 정해 주면 채운다. 비어 있으면 LegalPage 테스트가 실패해 출시 전에 드러난다
  email: '',
} as const

/** 약관과 처리방침의 시행일 */
export const LEGAL_EFFECTIVE_DATE = '2026년 12월 17일'
