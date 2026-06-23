# Marmitaria — Cliente + Servidor ICE (versão inicial)

Essa parte cobre a camada **cliente Java ↔ servidor Python** via ZeroC ICE,
com publicação no Kafka. As demais camadas (cozinha, workers) serão integradas
pelo restante do grupo.

---

## Estrutura

```
marmitaria/
├── slice/
│   └── marmitaria.ice       # Interface ICE compartilhada
├── servidor/
│   └── servidor.py          # Servidor Python (CardapioDigital)
└── cliente/
    ├── ClienteMarmitaria.java
    └── pom.xml
```

---

## Pré-requisitos

| Ferramenta      | Versão mínima | Instalação                          |
|-----------------|---------------|-------------------------------------|
| Python          | 3.9+          | —                                   |
| zeroc-ice (py)  | 3.7.x         | `pip install zeroc-ice`             |
| kafka-python    | —             | `pip install kafka-python`          |
| Java JDK        | 11+           | —                                   |
| Maven           | 3.8+          | —                                   |
| Apache Kafka    | qualquer      | Docker ou instalação local          |
| slice2py        | com zeroc-ice | vem junto com `pip install zeroc-ice` |
| slice2java      | 3.7.x         | vem com o ICE SDK Java              |

---

## Passo 1 — Gerar os stubs a partir do Slice

O arquivo `slice/marmitaria.ice` é o contrato compartilhado. Cada linguagem
precisa dos seus stubs gerados a partir dele.

**Python (servidor):**
```bash
cd servidor/
slice2py ../slice/marmitaria.ice
# Gera: Marmitaria/ (pasta com os módulos Python)
```

**Java (cliente):**
```bash
cd cliente/
slice2java ../slice/marmitaria.ice
# Gera: Marmitaria/ (pasta com as classes Java)
# Mova ou ajuste o classpath conforme necessário antes de compilar
```

---

## Passo 2 — Subir o Kafka

Se ainda não tiver Kafka rodando localmente, use Docker:

```bash
# Sobe Zookeeper + Kafka
docker run -d --name zookeeper -p 2181:2181 zookeeper:3.8
docker run -d --name kafka -p 9092:9092 \
  -e KAFKA_ZOOKEEPER_CONNECT=localhost:2181 \
  -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://localhost:9092 \
  -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
  confluentinc/cp-kafka:7.5.0

# Criar o tópico (aguarde ~10s após subir o Kafka)
docker exec kafka kafka-topics --create \
  --topic pedidos \
  --bootstrap-server localhost:9092 \
  --partitions 2 \
  --replication-factor 1
```

---

## Passo 3 — Rodar o servidor Python

```bash
cd servidor/
python servidor.py
# Padrão: ICE porta 10000, Kafka localhost:9092

# Ou com parâmetros explícitos:
python servidor.py --ice-port 10000 --kafka-broker localhost:9092
```

Saída esperada:
```
10:00:00 [SERVIDOR] INFO Conectando ao Kafka em localhost:9092 ...
10:00:01 [SERVIDOR] INFO Cardápio Digital pronto. Ouvindo na porta 10000 (ICE) | Kafka: localhost:9092
```

---

## Passo 4 — Compilar e rodar o cliente Java

```bash
cd cliente/

# Compilar (gera target/marmitaria-cliente-1.0-SNAPSHOT-shaded.jar)
mvn package -q

# Rodar (conecta em localhost:10000)
java -jar target/marmitaria-cliente-1.0-SNAPSHOT-shaded.jar

# Ou informando host e porta explicitamente (para AWS EC2):
java -jar target/marmitaria-cliente-1.0-SNAPSHOT-shaded.jar <IP_EC2> 10000
```

Interação no terminal:
```
=== Marmitaria Digital ===
Conectado ao servidor 127.0.0.1:10000

Informe a quantidade de marmitas por tamanho.
(Digite 0 para não pedir aquele tamanho)

Marmita P (insumos x1 + embalagem P): 2
Marmita M (insumos x2 + embalagem M): 0
Marmita G (insumos x3 + embalagem G): 1

--- Resumo do pedido ---
  2x Marmita P
  1x Marmita G
------------------------

Enviando pedido...
Resposta do servidor: Pedido recebido
```

---

## Verificar mensagem publicada no Kafka

```bash
docker exec kafka kafka-console-consumer \
  --topic pedidos \
  --bootstrap-server localhost:9092 \
  --from-beginning
```

Mensagem esperada (JSON):
```json
{
  "pedido_id": "A3F2C1B0",
  "timestamp": "2026-06-21T14:00:00.000000",
  "itens": [
    { "tamanho": "P", "quantidade": 2 },
    { "tamanho": "G", "quantidade": 1 }
  ]
}
```

---

## Para rodar na AWS EC2

1. Suba uma instância EC2 (Ubuntu 22.04)
2. Instale as dependências no servidor: `pip install zeroc-ice kafka-python`
3. Abra a porta **10000 (TCP)** no Security Group da instância
4. Rode o servidor apontando para o broker Kafka do grupo:
   ```bash
   python servidor.py --ice-port 10000 --kafka-broker <IP_KAFKA>:9092
   ```
5. No cliente Java, passe o IP público da EC2:
   ```bash
   java -jar target/*.jar <IP_PUBLICO_EC2> 10000
   ```

---

## Interface para o restante do grupo (cozinha)

A cozinha deve consumir o tópico Kafka `"pedidos"`. Cada mensagem é um JSON:

```json
{
  "pedido_id": "<string>",
  "timestamp": "<ISO 8601>",
  "itens": [
    { "tamanho": "P" | "M" | "G", "quantidade": <int> }
  ]
}
```

A chave Kafka da mensagem é o `pedido_id` (string).
