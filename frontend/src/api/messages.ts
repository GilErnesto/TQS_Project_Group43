const exact: Record<string, string>= {
  'The start time cannot be in the past.': 'A hora de início não pode estar no passado.',
  'You already have an active booking or trip.': 'Já tem uma reserva ou uma viagem em curso.',
  'The vehicle code is required.': 'Escolha um veículo.',
  'Add a payment method before booking a vehicle.': 'Adicione um método de pagamento antes de reservar.',
  'Vehicle not found.': 'Este veículo já não existe.',
  "The vehicle's client has not set its rules of use yet.": 'Este veículo ainda não pode ser reservado.',
  'You have no active booking.': 'Não tem nenhuma reserva ativa.',
  'You have a charge to pay. Pay it before booking or starting a trip.':
    'Tem um pagamento em falta. Pague-o antes de reservar ou começar uma viagem.',
  'The vehicle is not available. Someone else may have just booked it.':
    'Este veículo já não está disponível. Outra pessoa pode tê-lo reservado agora.',
  "The vehicle's battery is too low to book it.": 'A bateria deste veículo está baixa demais para o reservar.',
  'Your profile cannot use this type of vehicle at this client.': 'O seu perfil não pode usar este tipo de veículo aqui.',
  'You have no active booking. Book a vehicle, or choose an available vehicle to use now.':
    'Não tem reserva ativa. Reserve um veículo ou escolha um disponível para usar agora.',
  'You have no active booking. Book a vehicle first.': 'Não tem reserva ativa. Reserve um veículo primeiro.',
  'Your booking has expired.': 'A sua reserva expirou.',
  'The vehicle can no longer be used. Book another vehicle.': 'Este veículo já não pode ser usado. Reserve outro.',
  'You have no trip in progress.': 'Não tem nenhuma viagem em curso.',
  'Hub not found.': 'Este hub já não existe.',
  'End the trip at a hub of the client that owns the vehicle.':
    'Termine a viagem num hub da mesma rede do veículo.',
  'The hub has no free space. End the trip at another hub.': 'Este hub está cheio. Termine a viagem noutro hub.',
  'The hub code is required.': 'Escolha um hub.',
  'The request body is not valid.': 'O pedido não é válido.',
  'The month must be written as YYYY-MM.': 'Escolha um mês válido.',
  'No payment method registered.': 'Ainda não tem método de pagamento.',
  'The expiry month and year are required.': 'Indique o mês e o ano de validade.',
  'The expiry month must be between 1 and 12.': 'O mês de validade vai de 1 a 12.',
  'The expiry year must have four digits.': 'O ano de validade tem quatro algarismos.',
  'The card number must have 12 to 19 digits.': 'O número do cartão tem entre 12 e 19 algarismos.',
  'The CVC must have 3 or 4 digits.': 'O CVC tem 3 ou 4 algarismos.',
  'The MB WAY number must have 9 digits and start with 9.': 'O número MB WAY tem 9 algarismos e começa por 9.',
  'The card number is not valid.': 'O número do cartão não é válido.',
  'The card has expired.': 'O cartão já expirou.',
  'The card was declined by the payment sandbox.': 'O cartão foi recusado.',
  'The MB WAY number was declined by the payment sandbox.': 'O número MB WAY foi recusado.',
  'The request body is not valid JSON.': 'O pedido não é válido.',
  'The type of fault is required.': 'Escolha o tipo de avaria.',
  'The type of fault has at most 64 characters.': 'O tipo de avaria tem no máximo 64 caracteres.',
  'The severity is required.': 'Escolha a gravidade.',
  'Vehicle not found': 'Não há nenhum veículo com esse código.',
  'A retired vehicle cannot have a maintenance ticket.': 'Este veículo saiu da frota e já não leva tickets.',
  'The vehicle is in use; open the ticket after the trip ends.':
    'O veículo está numa viagem. Abra o ticket quando a viagem acabar.',
  'Ticket not found': 'Este ticket já não existe.',
  'A closed ticket cannot be taken.': 'Este ticket já foi fechado.',
  'A closed ticket cannot be assigned.': 'Este ticket já foi fechado.',
  'The ticket is already assigned.': 'Outro técnico já ficou com este ticket.',
  'The ticket is already assigned to this technician.': 'Já está com este ticket.',
  'The technician is not active.': 'A sua conta de técnico não está ativa.',
  'What was repaired is required.': 'Escreva o que foi reparado.',
  'The cause of the damage is required.': 'Escreva a causa da avaria.',
  'The ticket is already closed.': 'Este ticket já foi fechado.',
  'The ticket must be taken before it is closed.': 'Fique com o ticket antes de o fechar.',
  'The ticket is assigned to another technician.': 'Este ticket está com outro técnico.',
}

const patterns: [RegExp, (match: RegExpMatchArray) => string][]= [
  [/^A vehicle can be booked at most (\d+) hours in advance\.$/,
    m => `Só pode reservar com até ${m[1]} horas de antecedência.`],
  [/^You have booked vehicle (.+)\. Use it, or cancel the booking first\.$/,
    m => `Reservou o veículo ${m[1]}. Use-o ou cancele a reserva primeiro.`],
  [/^The vehicle is not at this hub\. It is at (.+)\.$/,
    m => `O veículo não está neste hub. Está em ${m[1]}.`],
  [/^The vehicle already has an open ticket: .+$/, () => 'Este veículo já tem um ticket aberto.'],
]

export function inPortuguese(message: string): string {
  if (exact[message]) {
    return exact[message]
  }
  for (const [pattern, write] of patterns) {
    const match= message.match(pattern)
    if (match) {
      return write(match)
    }
  }
  return message
}
