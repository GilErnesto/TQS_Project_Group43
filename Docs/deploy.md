# Links

https://deti-tqs-20.ua.pt/entrar

# PenedoMove: acesso e deploy

Verificado na VM a 18/12/2026. Nenhuma password está neste ficheiro: diz-se onde está cada uma.

## 1. Produção (VM deti-tqs-20.ua.pt)

A VM só responde a partir da rede da UA ou com a VPN da UA ligada.

| O quê | Endereço | Notas |
|---|---|---|
| Aplicação | https://deti-tqs-20.ua.pt/entrar | O porto 80 redireciona para HTTPS |
| Swagger UI | https://deti-tqs-20.ua.pt/swagger-ui.html | 81 caminhos na API |
| OpenAPI | https://deti-tqs-20.ua.pt/v3/api-docs | Público |
| Saúde do backend | https://deti-tqs-20.ua.pt/actuator/health | Deve dar `{"status":"UP"}` |
| Grafana | https://deti-tqs-20.ua.pt:3000 | Só HTTPS. Utilizador `admin` |
| Prometheus | sem porto publicado | Só dentro da rede do Docker, 7 dias de dados |
| Base de dados e broker MQTT | sem porto publicado | Só dentro da rede do Docker |

Portos abertos para o exterior: 22 (SSH), 80, 443 e 3000.

**Certificado.** É autoassinado (emitido pelo serviço `tls-init`, válido até 18/12/2027). O browser avisa: aceitar a exceção. Para renovar, parar a stack, apagar os volumes `tls-nginx` e `tls-grafana` e voltar a fazer deploy.

**DNS pela VPN.** Se o nome não resolver com a VPN ligada, o DNS da UA pode estar a responder só por TCP (acontece no cliente Check Point SNX). Confirmar com `dig +tcp deti-tqs-20.ua.pt @192.168.227.20`. Hoje devolveu `192.168.160.44`. Com o IP: `curl --resolve deti-tqs-20.ua.pt:443:192.168.160.44 https://deti-tqs-20.ua.pt/`.

### Contas de demonstração

| Email | Papel |
|---|---|
| `utilizador@demo.penedomove.pt` | USER |
| `gestor@demo.penedomove.pt` | CLIENT_MANAGER (cliente de demonstração) |
| `tecnico@demo.penedomove.pt` | TECHNICIAN |
| `admin@penedomove.local` | ADMIN (email por omissão do `deploy-setup.sh`) |

- Na página de login, "Entrar como" preenche a conta de utilizador, gestor ou técnico. O admin escreve-se à mão.
- Password das contas de demonstração: constante `DEMO_PASSWORD` em `frontend/src/auth/RoleSwitch.tsx`.
- Password do admin: variável `PENEDOMOVE_ADMIN_PASSWORD` em `/srv/penedomove/.env` na VM. Para a ler: `sudo grep PENEDOMOVE_ADMIN_PASSWORD /srv/penedomove/.env`.
- Password do Grafana: variável `GRAFANA_ADMIN_PASSWORD` no mesmo ficheiro.
- O simulador cria contas `sim-rider-NN@demo.penedomove.pt` (NN a partir de 01). O robô técnico usa `tecnico@demo.penedomove.pt`.

## 2. Aceder à VM por SSH

```
ssh <utilizador-UA>@deti-tqs-20.ua.pt
```

Credenciais UA. Ubuntu 24.04, 2 CPU, 3,7 GB de RAM, swap de 2 GB. As redes Docker usam `10.139.0.0/16`: nunca usar `172.18.0.0/16`, choca com a VPN.

Ver a stack e os registos (na VM):

```
sudo docker compose -p penedomove ps
sudo docker compose -p penedomove --env-file /srv/penedomove/.env -f docker-compose.yml -f docker-compose.prod.yml logs -f backend
```

O segundo comando precisa dos ficheiros `docker-compose*.yml`, que não ficam num sítio fixo na VM: o runner descarrega-os em cada deploy. Correr a partir de um clone do repositório, ou usar `sudo docker logs -f penedomove-backend-1`, que não precisa deles.

Túnel para o Grafana, se o porto 3000 não estiver acessível:

```
ssh -L 3000:127.0.0.1:3000 <utilizador-UA>@deti-tqs-20.ua.pt
```

Depois abrir `https://localhost:3000` (o Grafana serve só HTTPS).

Reiniciar o Grafana depois de mudar `infra/grafana/provisioning/alerting/slo.yml`: `sudo docker restart penedomove-grafana-1`.

## 3. Ferramentas e outros links

| O quê | Onde |
|---|---|
| Repositório | https://github.com/GilErnesto/TQS_Project_Group43 |
| Workflows | `ci.yml`, `quality.yml` (frontend, E2E, Trivy, desempenho), `notify.yml` |
| Imagens | `ghcr.io/gilernesto/tqs_project_group43/{backend,frontend,simulator}` |
| SonarCloud | https://sonarcloud.io/project/overview?id=GilErnesto_TQS_Project_Group43 (organização `gilernesto`) |
| Jira | https://tqs-project-43.atlassian.net, projeto `SCRUM` |
| Xray Cloud | https://xray.cloud.getxray.app, segredos `XRAY_CLIENT_ID` e `XRAY_CLIENT_SECRET` no GitHub |
| Painel Grafana | "PenedoMove backend" (`penedomove-backend`), pasta de alertas "PenedoMove" |
| Relatórios | `Docs/`: especificação do produto e manual de qualidade (`.docx` e `.pdf`), `diagrams/` |

Alertas SLO no Grafana (`infra/grafana/provisioning/alerting/slo.yml`): pesquisa p95 acima de 300 ms (5 min), reserva p95 acima de 500 ms (5 min), telemetria abaixo de 8 leituras por segundo (3 min). O terceiro mede o ritmo de leituras, não o atraso. O SLO3 (saída de zona) não tem alerta. Não há canal de notificação: um alerta só se vê no Grafana.

Segredos do GitHub Actions: `SONAR_TOKEN`, `SONAR_ORGANIZATION`, `SONAR_PROJECT_KEY`, `XRAY_CLIENT_ID`, `XRAY_CLIENT_SECRET`.

## 4. Pontos a ter em conta

- O `README.md` e o `infra/vm/README.md` têm partes desatualizadas: dizem que a VM serve só HTTP e que o Grafana não faz parte da produção. Hoje há HTTPS (autoassinado) e o Grafana está no porto 3000.
- O Dockerfile do backend compila com `maven:3-eclipse-temurin-27` e corre em `eclipse-temurin:25-jre-alpine`, mas o código e o CI usam Java 21.
- A base de dados usa `postgis/postgis:16-3.5` em todo o lado. O Dependabot ignora as atualizações major.
- Os dados de demonstração e as contas de demonstração ficam em produção.
