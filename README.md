# TQS_Project_Group43

![CI](https://github.com/Enrique-Or/TQS_Project_Group43/actions/workflows/ci.yml/badge.svg)

Gil Ernesto - 125031
Artur Yavorskyy - 125275
Enrique Ornelas - 124762
João Pereira - 125683

## Infrastructure

The team VM is `deti-tqs-20.ua.pt` (UA network or UA VPN, UA credentials). It runs SonarQube and the self-hosted GitHub runner. Setup, updates and the runner are described in [infra/sonarqube/README.md](infra/sonarqube/README.md).

SonarQube only listens on the VM's localhost. To open its UI, create an SSH tunnel and browse to http://localhost:9000:

```
ssh -L 9000:localhost:9000 <ua-user>@deti-tqs-20.ua.pt
```
