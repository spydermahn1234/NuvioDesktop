# The drum network

Makes `composeApp/src/desktopMain/resources/beat-tracking/drums.onnx`, which reads the kick, snare and hats for the Stage's
Beat Grid and the beat lights. Not part of the build: run it only to train again. The paths inside are the ones of the cloud
session it was made in (`/tmp/star`, `/tmp/bt`); numpy, scipy, soundfile, onnxruntime, torch (CPU), scikit-learn and ffmpeg.

1. `rz.py` reads single files out of the 181 GB STAR Drums zip on Zenodo; `dl.py` takes the first minute of 1,000 songs that
   are CC BY or CC BY-SA (never the NonCommercial ones), `data.py` turns them into the beat network's spectrogram and marks.
2. `train.py EPOCHS OUT.pt [START.pt]` trains `model.py` (158,000 weights; about half an hour on two cores).
3. `export.py OUT.pt drums.onnx`.

`mdb.py` and `ev.py` measure it on MDB Drums (23 real songs marked by hand, github.com/CarlSouthall/MDBDrums), step by step as
the grid shows them. That set is NonCommercial: it is for measuring only, never for training.
