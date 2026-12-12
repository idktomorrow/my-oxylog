export function HomeScreen({ onLogout }: { onLogout: () => void }) {
  return (
    <main className="screen">
      <h1>산소 기록</h1>
      {/* The "사진 찍기" button goes here in a later ticket. */}
      <div className="placeholder">곧 여기에서 측정기 사진을 찍을 수 있어요.</div>
      <button type="button" className="secondary" onClick={onLogout}>
        로그아웃
      </button>
    </main>
  )
}
