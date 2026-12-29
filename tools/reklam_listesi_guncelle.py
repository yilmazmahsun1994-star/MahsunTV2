#!/usr/bin/env python3
"""EasyList'ten alan adı kurallarını çekip app/src/main/assets/reklam_alanlari.txt dosyasını üretir.

Yalnızca "||alan.adi^" biçimindeki kurallar alınır (TV kutusunda hızlı çalışması için).
Satır biçimi:  a alan  -> her zaman engelle
               t alan  -> yalnızca üçüncü taraf istekse engelle
               p alan  -> yalnızca açılır pencere / yönlendirme ise engelle
Kaynak: https://github.com/easylist/easylist (GPLv3+ veya CC BY-SA 3.0+)
"""
import pathlib
import re
import sys
import urllib.request

TABAN = "https://raw.githubusercontent.com/easylist/easylist/master/easylist/"
DOSYALAR = [
    "easylist_adservers.txt",
    "easylist_adservers_popup.txt",
    "easylist_thirdparty.txt",
    "easylist_thirdparty_popup.txt",
]
KURAL = re.compile(r"^\|\|([a-z0-9-]+(?:\.[a-z0-9-]+)+)\^(?:\$([a-z,~-]+))?$")
TURLER = {
    frozenset(): "a",
    frozenset({"document"}): "a",
    frozenset({"third-party"}): "t",
    frozenset({"popup"}): "p",
    frozenset({"document", "popup"}): "p",
    frozenset({"popup", "third-party"}): "p",
}


def main(yerel=None):
    kurallar = {}
    for ad in DOSYALAR:
        if yerel:
            metin = (pathlib.Path(yerel) / ad).read_text("utf-8")
        else:
            metin = urllib.request.urlopen(TABAN + ad, timeout=60).read().decode("utf-8")
        for satir in metin.splitlines():
            m = KURAL.match(satir.strip())
            if not m:
                continue
            tur = TURLER.get(frozenset((m.group(2) or "").split(",")) - {""})
            if tur:
                kurallar.setdefault(m.group(1), set()).add(tur)

    satirlar = []
    for alan in sorted(kurallar):
        turler = kurallar[alan]
        satirlar += [f"{t} {alan}" for t in (["a"] if "a" in turler else sorted(turler))]
    if len(satirlar) < 1000:
        sys.exit("Beklenenden az kural bulundu, dosya güncellenmedi.")

    hedef = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/reklam_alanlari.txt"
    hedef.write_text(
        "# EasyList (https://easylist.to) - The EasyList authors - CC BY-SA 3.0 / GPLv3\n"
        "# tools/reklam_listesi_guncelle.py ile uretildi; degistirilmis alt kumedir.\n"
        + "\n".join(satirlar) + "\n", "utf-8")
    print(f"{len(satirlar)} kural -> {hedef}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else None)
