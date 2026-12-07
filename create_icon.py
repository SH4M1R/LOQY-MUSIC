from PIL import Image, ImageDraw, ImageFilter
from pathlib import Path
import math
root=Path(__file__).parent
s=1024
im=Image.new('RGBA',(s,s),(9,14,21,0))
d=ImageDraw.Draw(im)
# Dark navy circular field, subtle cyan rim.
d.ellipse((50,50,974,974), fill=(10,20,32,255), outline=(0,184,212,255), width=25)
# Gentle inner cyan light.
light=Image.new('RGBA',(s,s),(0,0,0,0))
l=ImageDraw.Draw(light)
for r in range(360,0,-1):
    f=1-r/360
    l.ellipse((512-r,512-r,512+r,512+r),fill=(0,int(56+66*f),int(83+45*f),int(4+15*f)))
im=Image.alpha_composite(im,light)
d=ImageDraw.Draw(im)
# LOQY emblem: circular ring with its characteristic three arms.
white=(237,249,255,255)
d.arc((220,220,804,804),0,360,fill=white,width=63)
for angle in (210,330,90):
    angle=math.radians(angle)
    start=(512+282*math.cos(angle),512+282*math.sin(angle))
    end=(512+425*math.cos(angle),512+425*math.sin(angle))
    d.line((start,end), fill=white, width=60)
    d.ellipse((end[0]-30,end[1]-30,end[0]+30,end[1]+30),fill=white)
# musical notes in the center: bright cyan blue with subtle second note.
cyan=(15,218,225,255)
blue=(22,143,255,255)
d.line([(490,383),(490,611)],fill=white,width=44)
d.line([(490,390),(649,357)],fill=white,width=48)
d.line([(649,360),(649,575)],fill=white,width=44)
d.ellipse((400,570,507,648),fill=cyan)
d.ellipse((560,545,667,623),fill=blue)
# preserve circular silhouette
mask=Image.new('L',(s,s),0)
m=ImageDraw.Draw(mask)
m.ellipse((40,40,984,984),fill=255)
im.putalpha(Image.composite(im.getchannel('A'), Image.new('L',(s,s),0),mask))
im.save(root/'ICONO_LOQY_MUSIC.png')
# Adaptive foreground: central app symbol within safe area
adaptive=im.resize((770,770), Image.Resampling.LANCZOS)
canvas=Image.new('RGBA',(1024,1024),(0,0,0,0))
canvas.alpha_composite(adaptive,(127,127))
canvas.save(root/'app/src/main/res/drawable/ic_launcher_foreground.png')
# legacy mipmaps
for density,sz in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    im.resize((sz,sz),Image.Resampling.LANCZOS).save(root/f'app/src/main/res/mipmap-{density}/ic_launcher.png')
