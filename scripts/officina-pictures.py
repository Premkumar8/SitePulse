"""Draws an invented number plate and a barcode, and writes a customer list. For the test only."""
import os, sys
from PIL import Image, ImageDraw, ImageFont
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def font(size):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"):
        if os.path.exists(p): return ImageFont.truetype(p, size)
    return ImageFont.load_default(size)
im = Image.new("RGB", (1400, 1000), (70, 75, 80)); d = ImageDraw.Draw(im)
d.rectangle((250, 400, 1150, 600), fill="white"); d.rectangle((250, 400, 320, 600), fill=(27, 63, 148)); d.rectangle((1080, 400, 1150, 600), fill=(27, 63, 148)); d.text((360, 420), "GB 120 AZ", font=font(130), fill=(20, 20, 20)); im.save(out + "/plate.png")
L = ["0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011"]; G = ["".join("1" if c == "0" else "0" for c in x)[::-1] for x in L]; R = ["".join("1" if c == "0" else "0" for c in x) for x in L]
P = {8: "LGLGGL"}; code = "8000000000019"
bits = "101" + "".join((L if p == "L" else G)[int(c)] for p, c in zip(P[8], code[1:7])) + "01010" + "".join(R[int(c)] for c in code[7:]) + "101"
im = Image.new("RGB", (900, 500), "white"); d = ImageDraw.Draw(im)
for i, b in enumerate(bits):
    if b == "1": d.rectangle((100 + i * 7, 100, 106 + i * 7, 400), fill="black")
im.save(out + "/code.png")
open(out + "/clienti.csv", "w", encoding="utf-8").write("Nome;Telefono;Targa;Marca;Modello;Scadenza revisione;Consenso promemoria\nRita Inventata;+390000000021;CC000DD;Fiat;Tipo;15/03/2027;si\nElio Finto;+390000000022;EE000FF;Ford;Focus;;no\nUgo Prova;+390000000009;GB120AZ;;;;\n")
