"""Reads the rendered emergency card back with a decoder that knows nothing about this codebase.

Why it is outside the JVM: the proof wanted is that a foreign implementation can read the symbol off the
pixels. opencv is not a dependency of this app and should not become one for a test, so this runs by hand.

    gradle :app:testDebugUnitTest --tests eg.rafeeq.app.EmergencyQrRasterShotTest
    cp app/build/reports/paparazzi/debug/images/<the two qr_raster images> /downloads/emergency_qr_raster_light.png
    pip install opencv-python-headless numpy pillow
    python3 app/src/test/resources/qr/decode_check.py

Both images must decode to exactly the payload written to app/build/qr-payload.txt. The plain detector needs a
nearest-neighbour upscale at this raster density; QRCodeDetectorAruco reads it either way.
"""

import cv2
import numpy as np
from PIL import Image

payload = open('/home/sandbox/rawi-native/app/app/build/qr-payload.txt', encoding='utf-8').read()
plain = cv2.QRCodeDetector()
aruco = cv2.QRCodeDetectorAruco()

for name in ['emergency_qr_dense_light', 'emergency_qr_dense_dark']:
    im = Image.open('/downloads/%s.png' % name).convert('RGB')
    w, h = im.size
    for factor in (1, 2, 3):
        big = im if factor == 1 else im.resize((w * factor, h * factor), Image.NEAREST)
        arr = np.array(big)[:, :, ::-1].copy()
        tp, _, _ = plain.detectAndDecode(arr)
        ta, _, _ = aruco.detectAndDecode(arr)
        print(name, 'x%d' % factor, 'plain', len(tp), tp == payload, '| aruco', len(ta), ta == payload)
