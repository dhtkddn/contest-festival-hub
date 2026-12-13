import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <section>
      <h1>페이지를 찾을 수 없어요</h1>
      <p>주소가 바뀌었거나 지워진 페이지예요.</p>
      <Link to="/">홈으로 가기</Link>
    </section>
  )
}
