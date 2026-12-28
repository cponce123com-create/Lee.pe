# Voces para crear audiolibros en Lee.pe

Esta rama solo guarda las voces que la app descarga cuando la persona lo pide. No contiene código de Lee.pe y no debe fusionarse con `main`.

## Origen y licencias

- **Modelo:** Pocket TTS en español, de Kyutai (CC BY 4.0), convertido a ONNX int8 por `sunpebble/voices` con el codificador de `myned-ai/pocket-tts-greek` (CC BY 4.0). El decodificador procede de la exportación de sherpa-onnx (CC BY 4.0).
- **Ocho voces (`es/voz_N.bin`):** calculadas con el codificador anterior a partir de fragmentos de *Crowdsourced high-quality Peruvian Spanish speech data set*, de Google, OpenSLR 73 (CC BY-SA 4.0). Estos archivos mantienen esa licencia. Los nombres que muestra la app son inventados.
- `es/encoder.onnx` es un grafo mínimo que entrega al motor la voz ya calculada.

No uses estas voces para hacerte pasar por una persona ni para presentar el audio como una grabación real.
