// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// Sky, land and clouds: everything that changes only with the hour.
uniform sampler2D clouds;
out vec4 result;
float clear(Cell c,int x,int y,float u,float v){
  float s=squareY(v),k=clamp((s-21.)/45.,0.,1.),sky=mix(TOP,HORIZON,pow(k,CURVE*.82)),o=sky,skyOn=(1.-STORM)*(1.-MURK*.8);
  int m=c.m;float b=c.b,n=c.n;
  if(m==BANK)return 0.;
  // Light round the sun, in wide soft rings.
  if(m<=FAR&&SUN.w>.5&&skyOn>0.){float d=length(vec2(u,v)-SUN.xy);
    if(d<SUN.z)o=mix(o,3.2,sm(0.,.6,skyOn));
    else o+=exp(-(d-SUN.z)/HALO)*GLOW*skyOn*clamp(2.22-o,0.,1.)*sm(4.,26.,s+(u<QUIETX||QUIETX>-99.&&u<48.?0.:14.));}
  if(m==SKY){
    if(NIGHT>.02){
      // The milky band, then the moon.
      float q=(u*.62+s*1.1-78.)/13.;o+=exp(-q*q)*(fbm(u/7.,v/5.)-.28)*1.15*NIGHT*(1.-k*.6);
      float veil=1.-sm(.5,.9,STORM); // no moon through a full storm
      if(MOON.w>.5){float k=7.45/MOON.z;vec2 p=(vec2(u,v)-MOON.xy)*k;float d=length(p);
        if(d<7.45){bool sea=length(p+vec2(2.2,1.8))<2.3||length(p+vec2(.2,3.))<1.5||length(p-vec2(2.6,1.6))<1.7||length(p+vec2(-1.6,3.6))<1.||length(p+vec2(1.6,-3.6))<.9||length(p+vec2(-4.6,1.4))<.7;
          o=mix(o,sea?2.05+(fbm(p.x+20.,p.y+20.)-.5)*.7:3.2,sm(.15,.7,NIGHT)*veil);}
        else o+=exp(-(d-7.45)/8.)*.95*NIGHT*veil;}}
  }else if(m==FAR){
    float behind=min(o,2.4);o=(b+n*LX*.62*LIT+n*MLX*.35*NIGHT)*GAIN+LIFT;
    if(b>2.2)o=mix(o,1.5*GAIN,STORM*.8*(1.-SETTLED));else o=min(o,behind-.42-STORM*.25);
    if(WHITE>0.)o+=WHITE*(.75+n*.45);
    o=mix(o,mix(sky,HORIZON,.4),HAZE*(.45+.55*sm(34.,68.,71.-(71.-v)/LANDS)));
  }else if(m==MID){
    o=mix((b+n*LX*.5*LIT)*GAIN*(1.-NIGHT*.62)+LIFT*.7,HORIZON*.8,HAZE*.34);if(WHITE>0.)o+=WHITE*(.55+n*.5);
  }else if(m==NEAR){
    o=(b+n*LX*.45*LIT+LIT*.12)*GAIN*(1.-NIGHT*.62)+LIFT*.35;if(WHITE>0.)o+=WHITE*(1.25+n*.35);
  }else if(m==TREE){
    // Snow lies along the upper edge of every bough.
    o=b+n*LX*.55*LIT+(LIT-.6)*.12;if(WHITE>0.)o+=WHITE*(b>.4?1.9:b>.27?.5:0.);
  }else if(m==WALL)o=mix(b-max(0.,LX)*.6*LIT-STORM*.35,1.,DIM);
  else if(m==SIDE)o=mix(b+max(0.,LX)*.5*LIT-STORM*.35,.8,DIM);
  else if(m==GLASS)o=mix(b,3.2,LAMP);
  // City walls: paler and flatter with haze, dark after sunset. Landmarks keep some floodlight.
  else if(m==BUILDING)o=mix(b*mix(.5+.5*GAIN,.42,DIM)-STORM*.15,HORIZON*.85,HAZE*.6);
  else if(m==LANDMARK)o=mix(b*mix(1.,.74,DIM)-STORM*.25,HORIZON*.85,HAZE*.2);
  else if(m==WIRE)o=mix(b,2.3,LAMP*.9);
  else{o=b*mix(1.,.6,NIGHT);if(WHITE>0.&&m==ROOF&&b>.25)o=mix(o,b<.36?2.25:2.75,WHITE);}
  // Fog takes the far things first. The top stays dark enough to read the name on.
  if(MURK>0.){float deep=m==SKY?.62:m==FAR?.86:m==MID?.66:m==BUILDING?.6:m==LANDMARK?.42:.3;
    o=mix(o,MISTTONE,clamp(MURK*deep*(.72+.5*fbm((u+HOUR*5.)/16.,v/5.))*sm(18.,46.,s),0.,.92));}
  if(FLASH>0.)o+=FLASH*(m==SKY?.9:.35+max(0.,-n)*.9);
  return o;}
void main(){
  ivec2 p=ivec2(gl_FragCoord.xy);Cell c=cellAt(p);float u=ux(p.x),v=uy(p.y),o=clear(c,p.x,p.y,u,v);
  if(c.m==SKY){
    // Fair weather clouds, sliding with the hour.
    if(FAIR>.01)for(int k=0;k<int(F[13].w);k++){
      vec4 a=texelFetch(clouds,ivec2(0,k),0);float ox=a.x+(HOUR-13.)*a.z,s=a.w,ly=v-a.y,px=u-ox;
      if(abs(px)>25.*s||ly<-18.*s||float(p.y-SHOREROW)>floor((a.y-71.)*2.+.5))continue;
      float best=0.,shade=0.,seed=0.;
      for(int i=1;i<20;i++){vec4 q=texelFetch(clouds,ivec2(i,k),0);float dx=(px-q.x)/q.z,dy=(ly-q.y)/q.z,e=1.-dx*dx-dy*dy;seed=q.w;if(e>best){best=e;shade=-dy*.62+dx*LX*.55;}}
      // A cloud comes and goes through the screen, edge first.
      if(best<=0.||FAIR*(.35+min(1.,best*2.2))<screenAt(p.x+5,p.y+3))continue;
      o=clamp(mix(CLOUD,CLOUD-.9,STORM)+shade*.75+(fbm(px/2.6+seed,ly/1.5)-.5)*.7-sm(-5.*s,.5,ly)*mix(.95,.35,STORM),0.,3.1)+FLASH*.6;}
    if(STORM>.01){
      // The storm bank comes down from the top.
      float grow=mix(1.,SKYS,.5);
      for(int k=0;k<3;k++){float kf=float(k),drift=HOUR*(3.+kf*3.),q=(u+drift)/(k==0?7.2:k==1?10.5:14.)+kf*1.7;
        float belly=sqrt(abs(sin(q+sin(q*.37)*1.2)))*(3.+kf*1.2),rag=(noise((u+drift)/20.,2.+kf)-.5)*12.+(noise((u+drift)/1.8,8.+kf)-.5)*1.6;
        float bottom=71.-(71.-mix(-18.-kf*4.,k==0?45.:k==1?32.:18.,STORM))*SKYS+(belly+rag)*grow;
        if(float(p.y-SHOREROW)<(bottom-71.)*2.){float roll=fbm((u+drift)/10.,v/4.+kf*5.);
          float d=(k==0?1.:k==1?.62:.22)+(roll-.45)*.75+sm(9.*grow,0.,bottom-v)*.62+FLASH*(.5+roll*.9);o=mix(o,d,sm(0.,.3,STORM));}}
      // Rain shafts lean across the far slopes.
      if(RAIN>.02&&squareY(v)>=42.){float q=sin((u+v*.5+HOUR*9.)/8.5);if(q>.1)o+=min(1.95-o,(q-.1)*.6)*RAIN;}}
    // The sky calms down around the words, so they can be read in any weather.
    o=mix(o,TOP,.9*sm(QUIETX+18.,QUIETX-3.,u)*sm(QUIETY+11.,QUIETY-3.,v));}
  result=pack(o);}
