#version 300 es
// Cells to screen pixels: hard edges, or the soft picture as far as it is out of focus.
precision highp float;
uniform highp sampler2D picture,soft;uniform float cell,high,veil,spread,lift;out vec4 result;
void main(){
  vec2 size=vec2(textureSize(picture,0)),at=vec2(gl_FragCoord.x,high-gl_FragCoord.y)/cell,from=vec2(at.x,min(at.y+lift,size.y-.5));result=texelFetch(picture,ivec2(from),0);
  if(veil>0.)result=mix(result,texture(soft,from/size),smoothstep(0.,.5,veil*spread*mix(.15,1.,at.y/size.y)));}
