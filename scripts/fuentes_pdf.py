#!/usr/bin/env python3
"""
Prepara las fuentes que la app incrusta en sus PDF (app/src/main/resources/fuentes-pdf).

Parte de las fuentes variables de Google Fonts (licencia OFL, ver licenses/),
fija el peso, deja solo los caracteres de WinAnsi y quita lo que un PDF no usa.
Al generar cada documento, la app reduce además la fuente a las letras que
aparecen en él (ver FuenteTtf.kt).

El interletraje (kerning) se conserva solo en la serif seminegra: es la de los
rubros, que suelen ir en mayúsculas, donde pares como «AV» o «TA» se notan.

Uso: python3 scripts/fuentes_pdf.py SourceSerif4.ttf SourceSans3.ttf
Requiere: fonttools
"""
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont, newTable
from fontTools.ttLib.tables._k_e_r_n import KernTable_format_0
from fontTools.varLib.instancer import instantiateVariableFont

DESTINO = Path(__file__).resolve().parent.parent / "app/src/main/resources/fuentes-pdf"
WINANSI = sorted({ord(bytes([b]).decode("cp1252")) for b in range(32, 256) if b not in (0x7F, 0x81, 0x8D, 0x8F, 0x90, 0x9D)})
CON_KERN = [c for c in WINANSI if chr(c).isalpha() or chr(c) in ".,:;-«»“”‘’()"]


def pares(fuente):
    """Pares de interletraje de GPOS (kern) como {(izq, der): ajuste}."""
    gpos, cmap, salida = fuente["GPOS"].table, fuente.getBestCmap(), {}
    nombres = [cmap[c] for c in CON_KERN]
    indices = {i for f in gpos.FeatureList.FeatureRecord if f.FeatureTag == "kern" for i in f.Feature.LookupListIndex}
    for i in sorted(indices):
        de_esta = {}
        for st in gpos.LookupList.Lookup[i].SubTable:
            st = getattr(st, "ExtSubTable", st)
            if st.LookupType != 2:
                continue
            cobertura = set(st.Coverage.glyphs)
            for a in nombres:
                if a not in cobertura:
                    continue
                if st.Format == 1:
                    for r in st.PairSet[st.Coverage.glyphs.index(a)].PairValueRecord:
                        if r.SecondGlyph in nombres:
                            de_esta.setdefault((a, r.SecondGlyph), getattr(r.Value1, "XAdvance", 0) or 0)
                else:
                    fila = st.Class1Record[st.ClassDef1.classDefs.get(a, 0)].Class2Record
                    for b in nombres:
                        v = fila[st.ClassDef2.classDefs.get(b, 0)].Value1
                        de_esta.setdefault((a, b), getattr(v, "XAdvance", 0) or 0)
        for k, v in de_esta.items():
            salida[k] = salida.get(k, 0) + v
    return {k: v for k, v in salida.items() if abs(v) >= 8}


def preparar(origen, ejes, archivo, nombre, kern=False):
    f = instantiateVariableFont(TTFont(origen), ejes)
    assert f["head"].unitsPerEm == 1000
    faltan = [hex(c) for c in WINANSI if c not in f.getBestCmap()]
    assert not faltan, faltan
    ajustes = pares(f) if kern else {}
    o = subset.Options()
    o.layout_features, o.hinting, o.notdef_outline, o.glyph_names = [], False, True, False
    o.drop_tables += ["GPOS", "GSUB", "GDEF", "STAT", "DSIG", "gasp", "meta", "HVAR", "MVAR", "avar"]
    s = subset.Subsetter(o)
    s.populate(unicodes=WINANSI)
    s.subset(f)
    # Solo la tabla de caracteres Unicode (3,1): la que lee FuenteTtf.
    f["cmap"].tables = [t for t in f["cmap"].tables if (t.platformID, t.platEncID, t.format) == (3, 1, 4)]
    assert len(f["cmap"].tables) == 1
    if ajustes:
        t = KernTable_format_0()
        t.version, t.coverage, t.apple, t.kernTable = 0, 1, False, ajustes
        f["kern"] = newTable("kern")
        f["kern"].version, f["kern"].kernTables = 0, [t]
    for r in f["name"].names:  # «Source» es nombre reservado: la versión modificada lleva otro.
        if r.nameID in (1, 3, 4, 6, 16):
            r.string = nombre
    f.save(DESTINO / archivo)
    print(archivo, (DESTINO / archivo).stat().st_size, "bytes,", len(f.getGlyphOrder()), "glifos,", len(ajustes), "pares")


if __name__ == "__main__":
    serif, sans = sys.argv[1:]
    DESTINO.mkdir(parents=True, exist_ok=True)
    preparar(serif, {"opsz": 11, "wght": 400}, "serif.ttf", "SJFSerif-Regular")
    preparar(serif, {"opsz": 14, "wght": 600}, "serif-seminegra.ttf", "SJFSerif-Semibold", kern=True)
    preparar(sans, {"wght": 400}, "sans.ttf", "SJFSans-Regular")
    preparar(sans, {"wght": 600}, "sans-seminegra.ttf", "SJFSans-Semibold")
