// One day turning into another, dot by dot. Digits, bars and train belong to the new day at once.
uniform sampler2D before,after;uniform float done;
out vec4 result;
void main(){
  ivec2 p=ivec2(gl_FragCoord.xy);
  result=texelFetch(cells,p,0).a>0.||screenAt(p.x,p.y)<done?texelFetch(after,p,0):texelFetch(before,p,0);}
