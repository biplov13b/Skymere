// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// The lake, then everything to four inks, what falls in front, the digits, and the colours sweeping out from the sun.
uniform sampler2D air;
uniform vec3 A[4],B[4];uniform float grey;
out vec4 result;
void main(){
  ivec2 p=ivec2(gl_FragCoord.xy);Cell c=cellAt(p);vec4 e=texelFetch(cells,p,0)*255.+.5;int fall=int(e.b),top=int(e.a),hue=c.hue,k=0;float u=ux(p.x),o=0.;
  if(p.y<SHOREROW)o=unpack(texelFetch(air,p,0));
  else if(c.m==WATER&&p.y<FLOORROW){
    float n=float(p.y-SHOREROW),d=n*.5,z=n/ROWS,deep=z*37.,t=TIME,bySun=SUN.w>.5&&1.-NIGHT>.3?1.:0.;
    float amp=(.4+deep*.085)*(1.+WIND*.9),row=n+mod(floor(t*2.5+1e-4),24.);
    float wob=sin(d*1.15+t*5.23599)*.6+sin(d*.47-t*2.617994+1.)*.9+sin(n*1.9+t*5.23599)*.45;
    float chop=sin(u*.33+d*.9+t*2.617994)*.5+sin(u*.17-d*.6-t*5.23599)*.5;
    // The reflection is squeezed, so the whole sky fits.
    ivec2 q=ivec2(clamp(int(floor(float(p.x)+(wob+chop*.9)*amp*2.+.5)),0,W-1),clamp(SHOREROW-1-int(floor(n*1.55*74./ROWS*float(SHOREROW)/142.+.5)),0,SHOREROW-1));
    o=unpack(texelFetch(air,q,0));hue=cellAt(q).hue;
    // Calm reflections near the shore, broken towards us.
    o=mix(o,mix(HORIZON,TOP,z),.16+z*.14)-.22-z*.2;
    // Glints: hair thin near the shore, longer and thicker towards us.
    float glint=noise(u/(5.+z*4.)+row*3.7,n*(.8-z*.35))+sin(d*2.1+u*.05+t*2.617994)*.12;
    if(glint>.76-WIND*.1)o+=.42*(1.-RAIN*.7);else if(glint<.2)o-=.27*(1.-RAIN*.7);
    // The light's broken path.
    float light=bySun>.5?(1.-NIGHT)*(1.-STORM)*(1.-MURK*.8)*GLITTER:MOON.w>.5?NIGHT*.95*(1.-STORM):0.;
    if(light>.02){float dx=abs(u-(bySun>.5?SUN.x:MOON.x)+wob*1.2)/(2.2+deep*.4);
      if(dx<1.5){float band=sin(n*(1.9-z*.5)-t*5.23599+sin(u*.8+d)*1.2),kk=(1.35-dx)*light;if((band*.5+.5)*kk>.36){o=max(o,2.1+kk*1.1);hue=0;}}}
    o+=FLASH*.5;
  }else o=c.m==GLASS?mix(c.b,3.2,LAMP):c.b*mix(1.,.6,NIGHT);
  int w=int(e.g);if(w>0){float v=float((w-1)%80)/79.*3.2;int way=(w-1)/80;o=way==0?max(o,v):way==1?v:min(o,v);hue=0;}
  if(c.m==BANK||p.y>=FLOORROW){
    // Snow settles on the bank and on the tips of the reeds.
    k=c.m==BANK&&SETTLED>0.&&p.y>0&&cellAt(p-ivec2(0,1)).m!=BANK&&SETTLED*.9>screenAt(p.x,p.y)?(NIGHT>.5?2:3):c.m==BANK&&c.b>.5&&NIGHT>.6?1:0;hue=0; // posts and railings stay visible on dark water
  }else{float v=clamp(o,0.,3.),f=floor(v);k=min(3,int(f)+(clamp((v-f-.06)/.88,0.,1.)>screenAt(p.x,p.y)?1:0));}
  if(fall>0){k=fall==5?3:fall==4?2:min(3,k+fall);hue=0;}
  if(top>0){k=min(3,top-1);hue=top==5?5:0;}
  if(NEGATIVE>.5)k=3-k;
  vec2 far=(vec2(p)-F[12].xy)*vec2(1.,1.1);bool now=WAVE>0.&&(WAVE>=1.||WAVE*1.4-length(far)/F[12].z>screenAt(p.x>>1,p.y>>1)*.4);
  vec3 ink=now?B[k]:A[k];
  if(hue==5)ink=vec3(.788,.314,.247);
  else if(hue>5){ // leaves and sand: a tint of the hour's own colours, paler under snow, in fog and at night
    vec3 own=hue==6?(k==0?vec3(.05,.15,.12):k==1?vec3(.13,.34,.20):k==2?vec3(.36,.60,.28):vec3(.80,.88,.55)):(k==0?vec3(.27,.13,.12):k==1?vec3(.60,.34,.20):k==2?vec3(.88,.62,.34):vec3(1.,.87,.62));
    ink=mix(ink,own,(p.y<SHOREROW?.62:.4)*(1.-NIGHT*.55)*(1.-STORM*.3)*(1.-WHITE*.9)*(1.-MURK*.75));}
  else if(hue>0){ // landmark colours that hold in every weather: red, pink, gold, green
    vec3 own=hue==1?(k==0?vec3(.26,.09,.14):k==1?vec3(.62,.17,.15):k==2?vec3(.89,.33,.20):vec3(1.,.70,.47)):hue==2?(k==0?vec3(.30,.12,.28):k==1?vec3(.68,.27,.46):k==2?vec3(.93,.49,.62):vec3(1.,.79,.82))
      :hue==3?(k==0?vec3(.24,.15,.17):k==1?vec3(.56,.34,.21):k==2?vec3(.86,.60,.30):vec3(1.,.87,.58)):(k==0?vec3(.08,.20,.23):k==1?vec3(.19,.42,.41):k==2?vec3(.38,.67,.58):vec3(.75,.92,.78));
    ink=mix(ink,own,p.y<SHOREROW?.82:.6);}
  if(grey>.5)ink=vec3(dot(ink,vec3(.299,.587,.114)));
  result=vec4(ink,1.);}
