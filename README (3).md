# USB-C Lamp (Android)

แอป Android ควบคุมโคมไฟผ่านพอร์ต USB-C (USB OTG / USB host)
เปิด/ปิด, ตั้งเวลาปิด, เปลี่ยนสี, ปรับความสว่าง, โหมด Fade / Strobe / Flash, ปรับความเร็ว

## ได้ไฟล์ APK จาก GitHub
1. อัปโหลดโปรเจกต์ทั้งหมดขึ้น repo (branch `main`)
2. แท็บ Actions → Build APK → รอจนเสร็จ → ดาวน์โหลด `USBCLamp-apk` จาก Artifacts
3. แตก zip แล้วติดตั้ง `app-debug.apk` บนมือถือ (อนุญาตติดตั้งจากแหล่งที่ไม่รู้จัก)

หรือเปิดโฟลเดอร์นี้ด้วย Android Studio แล้วกด Run

## ใช้งาน
เสียบโคมไฟ/บอร์ดเข้ามือถือ (ใช้สาย USB-C ที่รองรับข้อมูล) → กด "เชื่อมต่อโคมไฟ" → อนุญาตการใช้ USB
ถ้ายังไม่เชื่อมต่อ จะเห็นโคมไฟจำลองบนหน้าจอ

## โปรโตคอล (115200 baud, หนึ่งบรรทัดต่อคำสั่ง)
```
S <on 0|1> <r> <g> <b> <brightness 0-255> <mode solid|fade|strobe|flash> <speed 1-100>\n
```

## ตัวอย่างเฟิร์มแวร์ (ESP32 + NeoPixel)
```cpp
#include <Adafruit_NeoPixel.h>
#define PIN 5
#define N 16
Adafruit_NeoPixel px(N, PIN, NEO_GRB + NEO_KHZ800);
int on=0,r=255,g=150,b=60,br=200,sp=50; char mode[8]="solid";
void setup(){ Serial.begin(115200); px.begin(); }
void loop(){
  if(Serial.available()){
    String l=Serial.readStringUntil('\n');
    sscanf(l.c_str(),"S %d %d %d %d %d %7s %d",&on,&r,&g,&b,&br,mode,&sp);
  }
  float f=1; unsigned long t=millis(); String m=mode;
  if(m=="fade") f=0.5+0.5*sin(t/(2200.0-sp*20)*6.2832);
  else if(m=="strobe"){ float p=420-sp*3.7; f=fmod(t,p)<p*0.25; }
  else if(m=="flash"){ float p=1800-sp*15; f=fmod(t,p)<p*0.5; }
  float k=on? (br/255.0)*f : 0;
  for(int i=0;i<N;i++) px.setPixelColor(i,px.Color(r*k,g*k,b*k));
  px.show();
}
```
> โคมไฟ USB-C ทั่วไปใช้ USB เป็นแค่ไฟเลี้ยง สั่งงานไม่ได้ ต้องเป็นบอร์ดที่รับคำสั่งทาง USB serial เช่น ESP32 / Arduino / RP2040
> รองรับ Android เท่านั้น (iPhone ไม่เปิดให้แอปทั่วไปคุยกับอุปกรณ์ USB serial)
