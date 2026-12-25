#version 300 es
// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// Every picture here has its first row at the top. Lengths are cells, or units of two cells with the shore at 71.
precision highp float;
precision highp int;
precision highp sampler2D;
uniform vec4 F[15];
uniform sampler2D land, cells;
#define W int(F[0].x)
#define SHOREROW int(F[0].z)
#define FLOORROW int(F[0].w)
#define ORIGIN int(F[1].x)
#define SKYS F[1].y
#define LANDS F[1].z
#define ROWS F[1].w
#define SUN F[2]
#define MOON F[3]
#define TOP F[4].x
#define HORIZON F[4].y
#define CURVE F[4].z
#define QUIETY F[14].x
#define GAIN F[4].w
#define LIFT F[5].x
#define HAZE F[5].y
#define GLOW F[5].z
#define HALO F[5].w
#define CLOUD F[6].x
#define MISTTONE F[6].y
#define GLITTER F[6].z
#define NIGHT F[6].w
#define STORM F[7].x
#define RAIN F[7].y
#define SNOW F[7].z
#define WIND F[7].w
#define MIST F[8].y
#define MURK F[8].z
#define LAMP F[8].w
#define FAIR F[9].x
#define LIT F[9].y
#define LX F[9].z
#define MLX F[9].w
#define DIM F[10].x
#define SETTLED F[10].y
#define WHITE F[10].z
#define FLASH F[10].w
#define HOUR F[11].x
#define TIME F[11].y
#define NEGATIVE F[11].z
#define WAVE F[11].w
#define QUIETX F[13].x
const int SKY=0,FAR=1,MID=2,NEAR=3,TREE=4,BANK=5,WALL=6,SIDE=7,ROOF=8,GLASS=9,WOOD=10,WATER=12,BUILDING=13,LANDMARK=14,WIRE=15;
float hash(int x,int y){uint h=uint(x)*374761393u+uint(y)*668265263u;h=(h^(h>>13))*1274126177u;return float((h^(h>>16))>>8)/16777216.;}
float sm(float a,float b,float v){float t=clamp((v-a)/(b-a),0.,1.);return t*t*(3.-2.*t);}
float noise(float x,float y){float fx=floor(x),fy=floor(y);int xi=int(fx),yi=int(fy);float u=x-fx,v=y-fy;u=u*u*(3.-2.*u);v=v*v*(3.-2.*v);
  return mix(mix(hash(xi,yi),hash(xi+1,yi),u),mix(hash(xi,yi+1),hash(xi+1,yi+1),u),v);}
float fbm(float x,float y){return noise(x,y)*.55+noise(x*2.1,y*2.1)*.3+noise(x*4.3,y*4.3)*.15;}
float screenAt(int x,int y){int v=0;for(int b=0;b<3;b++){int p=(x>>b)&1,q=(y>>b)&1;v=v*4+(q==1?(p==1?1:3):p==1?2:0);}return(float(v)+.5)/64.;}
float ux(int x){return(float(x-ORIGIN)+.5)*.5-.5;}
float uy(int y){return 71.+(float(y-SHOREROW)+.5)*.5-.5;}
// The sky of the original square picture, stretched to this window.
float squareY(float v){return 71.-(71.-v)/SKYS;}
struct Cell{int m;float b,n;int hue;};
Cell cellAt(ivec2 p){vec4 a=texelFetch(land,p,0);return Cell(int(a.g*255.+.5),a.r*3.2,(a.b*255.-128.)/63.5,int(a.a*255.+.5));}
// A tone between -2 and 6 kept in two bytes.
vec4 pack(float v){float k=clamp((v+2.)/8.,0.,1.)*65535.;float hi=floor(k/256.);return vec4(hi/255.,(k-hi*256.)/255.,0.,1.);}
float unpack(vec4 a){return(floor(a.r*255.+.5)*256.+floor(a.g*255.+.5))/65535.*8.-2.;}
