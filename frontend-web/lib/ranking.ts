/** Podium ma sens dopiero przy pełnej trójce sklasyfikowanych zawodników. */
export function showRankingPodium(classifiedCount: number): boolean {
  return classifiedCount >= 3;
}
