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
  'Your booking has not started yet.': 'A sua reserva ainda não começou.',
  'The vehicle can no longer be used. Book another vehicle.': 'Este veículo já não pode ser usado. Reserve outro.',
  'You have no trip in progress.': 'Não tem nenhuma viagem em curso.',
  'Hub not found.': 'Este hub já não existe.',
  'The destination is out of range.': 'Escolha um destino dentro do mapa.',
  'The vehicle is not at a hub ready to be used.': 'Este veículo não está num hub pronto a ser usado.',
  'The vehicle is still in a trip. Close the ticket after the trip ends.':
    'O veículo ainda está numa viagem. Feche o ticket quando a viagem acabar.',
  'End the trip at a hub of the client that owns the vehicle.':
    'Termine a viagem num hub da mesma rede do veículo.',
  'The hub has no free space. End the trip at another hub.': 'Este hub está cheio. Termine a viagem noutro hub.',
  'The hub code is required.': 'Escolha um hub.',
  'The request body is not valid.': 'O pedido não é válido.',
  'The month must be written as YYYY-MM.': 'Escolha um mês válido.',
  'No payment method registered.': 'Ainda não tem método de pagamento.',
  'Add a payment method before paying.': 'Adicione um método de pagamento antes de pagar.',
  'There is no charge to pay with this id.': 'Este pagamento já não está em falta.',
  'The payment waits for your approval. Approve it and check again.': 'O pagamento espera a sua aprovação. Aprove-o e volte a verificar.',
  'The payment was refused. Try again or change the payment method.':
    'O pagamento foi recusado. Tente outra vez ou mude o método de pagamento.',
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
  'The vehicle has no trip before this ticket, so the repair cannot be charged.':
    'Este veículo não teve viagens antes do ticket, por isso a reparação não pode ser cobrada.',
  'Only a closed ticket can be marked free or charged.': 'Só um ticket fechado pode ser cobrado ou gratuito.',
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
  'A client with this name already exists': 'Já existe um cliente com este nome.',
  'Client not found': 'Este cliente já não existe.',
  'The client still has hubs, vehicles or active bookings':
    'O cliente ainda tem hubs, veículos ou reservas ativas. Retire-os primeiro.',
  'Unknown client': 'Este cliente já não existe.',
  'A hub with this code already exists': 'Já houve um hub com este código. Escolha outro.',
  'Hub not found': 'Este hub já não existe.',
  'The capacity cannot be lower than the vehicles at the hub':
    'A capacidade não pode ficar abaixo dos veículos que estão no hub.',
  'The hub still has vehicles or active bookings': 'O hub ainda tem veículos ou reservas ativas.',
  'Unknown hub': 'Este hub já não existe.',
  'The hub belongs to another client': 'O hub pertence a outro cliente.',
  'A vehicle with this identifier already exists': 'Já existe um veículo com este código.',
  'The hub has no free space': 'O hub está cheio.',
  'A vehicle can only be moved to a hub of its own client': 'Um veículo só pode ser movido para um hub do seu próprio cliente.',
  'The vehicle is already at this hub': 'O veículo já está neste hub.',
  'Zone not found': 'Esta zona já não existe.',
  'The area must be a valid GeoJSON Polygon or MultiPolygon':
    'A área não é válida. Marque pelo menos três pontos, sem as linhas se cruzarem.',
  'Alert not found': 'Este alerta já não existe.',
  'The alert is already closed': 'Este alerta já foi fechado.',
  'Only client manager and technician accounts can be created here':
    'Aqui só se criam contas de gestor de cliente e de técnico.',
  'A client manager must be linked to a client': 'Um gestor de cliente precisa de um cliente.',
  'A technician cannot belong to a client': 'Um técnico não pertence a nenhum cliente.',
  'An admin cannot deactivate their own account': 'Não pode desativar a sua própria conta.',
  'An admin cannot change their own role': 'Não pode alterar o seu próprio papel.',
  'The password must have at most 72 bytes': 'A palavra-passe não pode ter mais de 72 bytes.',
  'The technician is required.': 'Escolha um técnico.',
  'Technician not found.': 'Este técnico já não existe.',
  'The account is not a technician.': 'Esta conta não é de técnico.',
  'The maximum duration must be between 1 and 1440 minutes.': 'A duração máxima tem de estar entre 1 e 1440 minutos.',
  'The overtime rate per minute must be an amount of euros from 0 up to 2 decimal places.':
    'O preço por minuto do tempo extra tem de ser um valor em euros, a partir de 0 e com até 2 casas decimais.',
  'The no-show fee must be an amount of euros from 0 up to 2 decimal places.':
    'A taxa de não comparência tem de ser um valor em euros, a partir de 0 e com até 2 casas decimais.',
  'Let at least one user profile use one vehicle type.':
    'Permita pelo menos um tipo de veículo a um perfil de utilizador.',
  'Each rate needs a vehicle type and a user profile.': 'Cada preço precisa de um tipo de veículo e de um perfil.',
  'The rules are required.': 'Indique as regras.',
  'Choose at least one day of the week.': 'Escolha pelo menos um dia da semana.',
  'The time is required.': 'Indique a hora.',
  'Confirm that bookings will be made on your behalf.': 'Confirme que autoriza as reservas em seu nome.',
  'Recurring booking not found.': 'Esta reserva semanal já não existe.',
  'Charge not found.': 'Não há nenhuma cobrança com esse identificador.',
  'The charge was already refunded.': 'Esta cobrança já foi reembolsada.',
  'Only a paid charge can be refunded.': 'Só é possível reembolsar uma cobrança paga.',
  'The payment of this charge was not found.': 'Não foi encontrado o pagamento desta cobrança.',
}

const stateWord: Record<string, string>= {
  AVAILABLE: 'disponível',
  RESERVED: 'reservado',
  IN_USE: 'em viagem',
  UNAVAILABLE: 'com bateria baixa',
  MAINTENANCE: 'em manutenção',
  RETIRED: 'fora da frota',
}

const patterns: [RegExp, (match: RegExpMatchArray) => string][]= [
  [/^A vehicle can be booked at most (\d+) hours in advance\.$/,
    m => `Só pode reservar com até ${m[1]} horas de antecedência.`],
  [/^You have booked vehicle (.+)\. Use it, or cancel the booking first\.$/,
    m => `Reservou o veículo ${m[1]}. Use-o ou cancele a reserva primeiro.`],
  [/^The vehicle is not at this hub\. It is at (.+)\.$/,
    m => `O veículo não está neste hub. Está em ${m[1]}.`],
  [/^The vehicle already has an open ticket: .+$/, () => 'Este veículo já tem um ticket aberto.'],
  [/^A vehicle cannot go from (\w+) to (\w+) by hand$/,
    m => `Um veículo ${stateWord[m[1]] ?? m[1]} não pode passar a ${stateWord[m[2]] ?? m[2]} à mão.`],
  [/^A (\w+) vehicle cannot be moved$/, m => `Um veículo ${stateWord[m[1]] ?? m[1]} não pode mudar de hub.`],
  [/^Unknown client: .+$/, () => 'Este cliente já não existe.'],
  [/^The email (.+) is already registered$/, m => `O email ${m[1]} já tem conta.`],
  [/^Account not found: .+$/, () => 'Esta conta já não existe.'],
  [/^The password must have at least (\d+) characters$/,
    m => `A palavra-passe tem de ter pelo menos ${m[1]} caracteres.`],
  [/^The price per minute of .+ for .+ must be an amount of euros from 0 up to 2 decimal places\.$/,
    () => 'O preço por minuto tem de ser um valor em euros, a partir de 0 e com até 2 casas decimais.'],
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
