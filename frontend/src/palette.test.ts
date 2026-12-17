import { describe, expect, it } from 'vitest'
import css from './index.css?raw'
import { pebbleSvg } from './user/pebbleSvg'

function tokens(): Record<string, string> {
  const root= css.slice(css.indexOf(':root'), css.indexOf('}', css.indexOf(':root')))
  return Object.fromEntries([...root.matchAll(/--([a-z-]+):\s*(#[0-9A-Fa-f]{6});/g)].map(match => [match[1], match[2]]))
}

function luminance(hex: string): number {
  const [r, g, b]= [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map(c => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrast(a: string, b: string): number {
  const [light, dark]= [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (light + 0.05) / (dark + 0.05)
}

describe('mountain palette', () => {
  it('is built on forest green and earth brown', () => {
    // Testa: as cores base do site são verde-floresta e castanho-terra.
    // Como: lê as variáveis de :root do index.css.
    // Espera: granito e musgo em verde, terra e xisto em castanho, e areia como castanho claro.
    const t= tokens()
    expect(t.granito).toBe('#24402F')
    expect(t.musgo).toBe('#2A7352')
    expect(t.terra).toBe('#7A5233')
    expect(t.xisto).toBe('#5C4B3A')
    expect(t.areia).toBe('#E6D3AE')
    expect(t.giesta).toBeUndefined()
  })

  it.each([
    ['granito', 'nevoa'], ['granito', 'branco'], ['granito', 'areia'],
    ['xisto', 'nevoa'], ['xisto', 'branco'], ['xisto', 'areia'],
    ['branco', 'terra'], ['terra', 'nevoa'], ['terra', 'areia'],
    ['musgo', 'nevoa'], ['musgo', 'branco'], ['limite', 'nevoa'],
  ])('keeps %s readable on %s', (text, background) => {
    // Testa: todo o texto cumpre o contraste mínimo WCAG AA (R-25).
    // Como: calcula a razão de contraste entre a cor do texto e a do fundo a partir dos tokens.
    // Espera: pelo menos 4.5.
    const t= tokens()
    expect(contrast(t[text], t[background])).toBeGreaterThanOrEqual(4.5)
  })

  it('paints the main button green with white text', () => {
    // Testa: o botão principal clicável é verde.
    // Como: procura a regra .button.primary no index.css.
    // Espera: fundo musgo, texto branco, e nenhum castanho no fundo.
    const rule= css.match(/\.button\.primary\s*\{([^}]*)\}/)?.[1] ?? ''
    expect(rule).toContain('background: var(--musgo)')
    expect(rule).toContain('color: var(--branco)')
  })

  it('paints a hub with vehicles in green with white text, and an empty one in the page colour', () => {
    // Testa: o seixo de um hub, que se clica, usa o verde.
    // Como: gera o SVG com e sem veículos.
    // Espera: verde-musgo com número branco, ou fundo da página com número verde-escuro, e contorno verde-escuro.
    expect(pebbleSvg(40, '3')).toContain('fill="#2A7352"')
    expect(pebbleSvg(40, '3')).toContain('fill="#FFFFFF">3<')
    expect(pebbleSvg(40, '0', false, true)).toContain('fill="#EEF3EF"')
    expect(pebbleSvg(40, '0', false, true)).toContain('fill="#24402F">0<')
    expect(pebbleSvg(40, '3')).toContain('stroke="#24402F"')
  })
})
