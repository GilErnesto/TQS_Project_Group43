import { describe, expect, test } from 'vitest'
import { inPortuguese } from './messages'

describe('inPortuguese', () => {
  test('translates the password length rules', () => {
    expect(inPortuguese('The password must have at least 8 characters')).toBe('A palavra-passe tem de ter pelo menos 8 caracteres.')
    expect(inPortuguese('The password must have at most 72 bytes')).toBe('A palavra-passe não pode ter mais de 72 bytes.')
  })

  test('translates the refusal of an admin changing their own role', () => {
    expect(inPortuguese('An admin cannot change their own role')).toBe('Não pode alterar o seu próprio papel.')
  })
})
