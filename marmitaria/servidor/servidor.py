# servidor/servidor.py
# Servidor ICE do Cardápio Digital — Python
#
# Responsabilidades:
#   1. Receber pedidos dos clientes via ICE (síncrono, bloqueante)
#   2. Publicar cada pedido no tópico Kafka "pedidos"
#   3. Retornar "Pedido recebido" ao cliente
#
# Dependências:
#   pip install zeroc-ice kafka-python
#
# Geração dos stubs Python a partir do slice:
#   slice2py ../slice/marmitaria.ice
#
# Uso:
#   python servidor.py [--kafka-broker localhost:9092] [--ice-port 10000]

import sys
import Ice
import json
import uuid
import logging
import argparse
from datetime import datetime
from kafka import KafkaProducer
from kafka.errors import KafkaError

# Stubs gerados pelo slice2py — ficam na mesma pasta após rodar slice2py
import Marmitaria

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [SERVIDOR] %(levelname)s %(message)s",
    datefmt="%H:%M:%S",
)
log = logging.getLogger(__name__)

TOPICO_PEDIDOS = "pedidos"


class CardapioDigitalImpl(Marmitaria.CardapioDigital):
    """Implementação do servant ICE CardapioDigital."""

    def __init__(self, producer: KafkaProducer):
        self._producer = producer

    def fazerPedido(self, itens, current=None):
        pedido_id = str(uuid.uuid4())[:8].upper()

        # Monta dicionário legível para o Kafka
        payload = {
            "pedido_id": pedido_id,
            "timestamp": datetime.utcnow().isoformat(),
            "itens": [
                {
                    "tamanho": _tamanho_str(item.tamanho),
                    "quantidade": item.quantidade,
                }
                for item in itens
            ],
        }

        log.info(
            "Pedido %s recebido — %d tipo(s) de marmita",
            pedido_id,
            len(itens),
        )

        # Publica no Kafka de forma síncrona (get() garante entrega antes de responder)
        try:
            future = self._producer.send(
                TOPICO_PEDIDOS,
                key=pedido_id.encode(),
                value=json.dumps(payload).encode(),
            )
            future.get(timeout=5)  # bloqueia até confirmação do broker
            log.info("Pedido %s publicado no tópico '%s'", pedido_id, TOPICO_PEDIDOS)
        except KafkaError as exc:
            log.error("Falha ao publicar pedido %s no Kafka: %s", pedido_id, exc)
            # Mesmo com falha no Kafka, o cliente recebe confirmação.
            # Em versão futura: dead-letter queue ou retry.

        return "Pedido recebido"


def _tamanho_str(tamanho) -> str:
    mapa = {
        Marmitaria.TamanhoMarmita.P: "P",
        Marmitaria.TamanhoMarmita.M: "M",
        Marmitaria.TamanhoMarmita.G: "G",
    }
    return mapa.get(tamanho, "?")


def parse_args():
    parser = argparse.ArgumentParser(description="Servidor ICE — Cardápio Digital")
    parser.add_argument(
        "--kafka-broker",
        default="localhost:9092",
        help="Endereço do broker Kafka (padrão: localhost:9092)",
    )
    parser.add_argument(
        "--ice-port",
        type=int,
        default=10000,
        help="Porta ICE do servidor (padrão: 10000)",
    )
    return parser.parse_args()


def main():
    args = parse_args()

    # Inicializa producer Kafka
    log.info("Conectando ao Kafka em %s ...", args.kafka_broker)
    producer = KafkaProducer(bootstrap_servers=args.kafka_broker)

    # Inicializa runtime ICE
    with Ice.initialize(sys.argv) as communicator:
        adapter = communicator.createObjectAdapterWithEndpoints(
            "CardapioAdapter",
            f"tcp -p {args.ice_port}",
        )

        servant = CardapioDigitalImpl(producer)
        adapter.add(servant, communicator.stringToIdentity("CardapioDigital"))
        adapter.activate()

        log.info(
            "Cardápio Digital pronto. Ouvindo na porta %d (ICE) | Kafka: %s",
            args.ice_port,
            args.kafka_broker,
        )
        communicator.waitForShutdown()

    producer.close()
    log.info("Servidor encerrado.")


if __name__ == "__main__":
    main()
