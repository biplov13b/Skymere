// Adapted for Android from the chatcn "Pixel weather" component by Aaditya Chowdhury (https://chatcn.dev), used under the chatcn License.
// Over the still picture: stars and birds, chimney smoke, mist. The lake reflects this.
uniform sampler2D still;
out vec4 result;
void main(){
  ivec2 p=ivec2(gl_FragCoord.xy);int m=cellAt(p).m;float o=unpack(texelFetch(still,p,0)),u=ux(p.x),v=uy(p.y);
  float s=texelFetch(cells,p,0).r*255.;if(s>.5)o=(s-1.)/254.*3.2;
  // Chimney smoke, while the lamps are on. Wind lays it flat.
  float smoke=F[12].w;
  if(smoke>.05&&m<WALL&&v<F[13].z+3.&&v>F[13].z-22.&&u>F[13].y-6.&&u<F[13].y+28.)for(int n=0;n<12;n++){
    float a=fract(float(n)/12.+TIME/2.4);vec2 c=vec2(F[13].y+sin(a*5.+float(n))*(.6+a*1.5)+a*(7.+WIND*14.),F[13].z-a*17.*(1.-WIND*.55));
    if(length(vec2(u+.25,v+.25)-c)<=.5+a*2.5)o+=(1.-a)*.6*smoke;}
  // Mist lies on the far shore.
  if(MIST>.02&&v>=52.&&(m<=TREE||m==BUILDING)){float a=(v-67.)/3.2,b=(v-60.-sin(u/17.)*1.5)/2.;
    float lie=(exp(-a*a)*.85+exp(-b*b)*.5*sm(90.,40.,u))*(.55+.6*fbm((u+HOUR*5.)/12.,v/2.5))*MIST;o=mix(o,MISTTONE,clamp(lie,0.,.9)*(m==BUILDING?.6:1.));}
  result=pack(o);}
