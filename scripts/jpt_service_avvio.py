"""Avvio del servizio jpt_service di AMBER (Lab 6) con tre correzioni, senza modificare il codice di AMBER.

Il file si monta nel container e sostituisce il comando dell'immagine:

    docker run -d --name jpt-service -p 5001:5001 \
        -v <progetto>/scripts/jpt_service_avvio.py:/service/jpt_service_avvio.py \
        jpt-service python jpt_service_avvio.py

Correzioni, provate e descritte in benchmarking.md:
1. torch è importato prima di TensorFlow. Nell'ordine di service.py (prima TensorFlow, poi torch) il processo
   termina all'avvio con "random_device could not be read".
2. Ogni endpoint usa il proprio modello. setup.load_models carica FCN, OSCNN e Rocket ma registra FCN anche
   sotto "OSCNN" e "Rocket": senza correzione /predict/oscnn e /predict/rocket rispondono con FCN.
3. OSCNN gira sulla CPU e riceve dati float32. Il wrapper usa "cuda:0" come dispositivo predefinito e
   service.py converte i dati in float64, mentre i pesi del modello sono float32 ("expected scalar type Double").
"""
import torch  # noqa: F401  (correzione 1: deve precedere TensorFlow)

import runpy

import numpy as np

import setup
from config import FCN_PATH, OSCNN_PATH, Rocket_PATH
from wrap_fcn import FCN
from wrap_oscnn import OSCNN
from wrap_rocket import Rocket


class _OscnnFloat32:
    """OSCNN che converte l'ingresso in float32, il tipo dei pesi del modello."""

    def __init__(self, modello):
        self._modello = modello

    def predict(self, x):
        return self._modello.predict(np.asarray(x, dtype=np.float32))


def carica_modelli():
    fcn = FCN()
    fcn.load(FCN_PATH)
    oscnn = OSCNN(device="cpu")
    oscnn.load(OSCNN_PATH)
    rocket = Rocket()
    rocket.load(Rocket_PATH)
    print("Modelli caricati: FCN, OSCNN (CPU, float32), Rocket", flush=True)
    return {"FCN": fcn, "OSCNN": _OscnnFloat32(oscnn), "Rocket": rocket}


# Correzione 2: service.py esegue "from setup import load_models", quindi legge questa versione.
setup.load_models = carica_modelli

runpy.run_path("service.py", run_name="__main__")
