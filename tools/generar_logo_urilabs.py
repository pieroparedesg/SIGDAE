"""uRi Labs - logotipo vectorial, calcado de img/urilabs_logo.png (el original no se modifica).

Salida: img/urilabs/*.svg  (horizontal y monograma, en color y en blanco) y la copia del monograma que usa la aplicacion.
Uso: python -I herramientas/generar_logo_urilabs.py
"""
import os

RAIZ = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
OUT = os.path.join(RAIZ, 'img', 'urilabs')
APP = os.path.join(RAIZ, 'sigdae-app', 'src', 'main', 'resources', 'static', 'img', 'urilabs.svg')
VERDE, ORO = '#0A5A43', '#C9A45C'

# u + R en una sola pieza (la u comparte el asta de la R)
UR = ('M62 350Q62 332 80 332H202Q220 332 220 350V660C220 755 286 822 368 822S513 755 513 660V86Q513 66 533 66H890'
      'C1055 66 1180 195 1180 355C1180 474 1110 570 1008 614L1213 918V950H1050Q1032 950 1022 935L835 644H732V492H890'
      'C962 492 1018 432 1018 355S962 216 890 216H677V660C677 834 539 975 369 975S62 834 62 660Z')
ASTA_I = '<rect x="1283" y="332" width="162" height="503" rx="20"/>'
PIN = ('M1364 292C1320 238 1276 196 1276 144A87 87 0 1 1 1450 144C1450 196 1408 238 1364 292Z'
       'M1364 106a38 38 0 1 0 0.1 0Z')
PISTA = 'M732 567H850Q880 567 897 592L1105 910Q1122 935 1150 935H1362'
NODO = '<circle cx="1401" cy="933" r="34.5" fill="none" stroke="%s" stroke-width="33"/>'
# "Labs": palo seco geometrico y ligero, en coordenadas del original
LABS = ('M729 303V494H826'
        'M866 392C876 381 889 376 905 376C938 376 955 395 955 427V508'
        'M955 435H906C877 435 861 447 861 466S877 496 902 496C934 496 955 475 955 445'
        'M1012 290V508'
        'M1012 410C1023 388 1043 376 1066 376C1100 376 1124 402 1124 436S1100 496 1066 496C1043 496 1023 485 1012 463'
        'M1243 395C1231 382 1217 376 1202 376C1179 376 1165 389 1165 406C1165 424 1182 430 1207 436'
        'C1233 442 1250 450 1250 468S1233 496 1207 496C1188 496 1171 489 1159 477')


def monograma(tinta, acento, calado=False):
    pista = '<path d="%s" fill="none" stroke="%s" stroke-width="29"/>'
    if calado:   # version de una sola tinta: la pista es un calado dentro de la R y sigue en blanco fuera de ella
        letras = ('<mask id="m" maskUnits="userSpaceOnUse" x="0" y="0" width="1500" height="1040">'
                  '<rect width="1500" height="1040" fill="#fff"/>' + pista % (PISTA, '#000') + '</mask>'
                  '<path fill="%s" mask="url(#m)" d="%s"/>' % (tinta, UR))
        trazo = pista % ('M1196 935H1362', acento)
    else:
        letras = '<path fill="%s" d="%s"/>' % (tinta, UR)
        trazo = pista % (PISTA, acento)
    return (letras + '<g fill="%s">%s</g>' % (tinta, ASTA_I) +
            '<path fill="%s" fill-rule="evenodd" d="%s"/>' % (acento, PIN) + trazo + NODO % acento)


def labs(tinta):
    return ('<path transform="translate(-150 -425) scale(2.5)" fill="none" stroke="%s" stroke-width="23" '
            'stroke-linejoin="round" d="%s"/>' % (tinta, LABS))


def svg(caja, ancho, alto, cuerpo, titulo):
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="%s" width="%d" height="%d" role="img" aria-label="%s">'
            '<title>%s</title>%s</svg>\n') % (caja, ancho, alto, titulo, titulo, cuerpo)


def guardar(ruta, texto):
    with open(ruta, 'w', encoding='utf-8', newline='\n') as f:
        f.write(texto)


def main():
    os.makedirs(OUT, exist_ok=True)
    for sufijo, tinta, acento, calado in (('', VERDE, ORO, False), ('-blanco', '#FFFFFF', '#FFFFFF', True)):
        m = monograma(tinta, acento, calado)
        guardar(os.path.join(OUT, 'urilabs-monograma%s.svg' % sufijo), svg('-23 -260 1560 1560', 1024, 1024, m, 'uRi'))
        guardar(os.path.join(OUT, 'urilabs-horizontal%s.svg' % sufijo),
                svg('0 -5 3050 1050', 3050, 1050, m + labs(tinta), 'uRi Labs'))
    guardar(APP, svg('-23 -260 1560 1560', 96, 96, monograma(VERDE, ORO), 'uRi Labs'))
    print('ok', sorted(os.listdir(OUT)), os.path.getsize(APP), 'bytes en la app')


if __name__ == '__main__':
    main()
