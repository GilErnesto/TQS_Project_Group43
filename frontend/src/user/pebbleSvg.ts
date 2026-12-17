const OUTLINE= 'M50 6C74 4 94 20 95 46C96 72 78 93 52 94C26 95 6 79 5 53C4 27 24 8 50 6Z'

export function pebbleSvg(size: number, label: string, selected= false, empty= false): string {
  const stroke= selected ? 9 : 5
  const fill= empty ? '#EEF3EF' : '#7A5233'
  const ink= empty ? '#24402F' : '#FFFFFF'
  const text= label
    ? `<text x="50" y="52" text-anchor="middle" dominant-baseline="central" font-size="${label.length > 2 ? 34 : 44}" font-weight="700" fill="${ink}">${label}</text>`
    : ''
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="${size}" height="${size}" aria-hidden="true"><path d="${OUTLINE}" fill="${fill}" stroke="#24402F" stroke-width="${stroke}"/>${text}</svg>`
}
