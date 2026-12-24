#version 300 es
// One direction of the soft focus behind the city list. Nearly sharp at the top, softest at the bottom.
precision highp float;
uniform highp sampler2D picture;uniform vec2 along;uniform float veil,spread,lift;out vec4 result;
void main(){
  ivec2 p=ivec2(gl_FragCoord.xy),size=textureSize(picture,0);float s=max(veil*spread*mix(.15,1.,max(0.,gl_FragCoord.y-lift)/float(size.y)),.01),all=0.;vec3 sum=vec3(0.);
  for(int i=-12;i<=12;i++){float w=exp(-float(i*i)/(2.*s*s));all+=w;sum+=w*texelFetch(picture,clamp(p+ivec2(along)*i,ivec2(0),size-1),0).rgb;}
  result=vec4(sum/all,1.);}
