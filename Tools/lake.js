// Original still illustration. Render only on layout changes, never on a frame loop.
(() => {
  const lake = document.getElementById('lake');
  const ctx = lake.getContext('2d', {alpha:false});
  let scheduled = false;
  function draw() {
    scheduled = false;
    const w = lake.clientWidth, h = lake.clientHeight;
    if (!w || !h) return;
    const scale = Math.min(devicePixelRatio || 1, 2, 2400/w, 2160/h);
    const W = lake.width = Math.round(w*scale);
    const H = lake.height = Math.round(h*scale);
    ctx.setTransform(W/w,0,0,H/h,0,0);
    const horizon = h*.605, unit=Math.min(w/1050,h/680,1.22);
    let seed=81821;
    function rnd(){ seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296; }
    function fill(color,x=0,y=0,a=w,b=h){ctx.fillStyle=color;ctx.fillRect(x,y,a,b);}
    function grad(y1,y2,colors){
      const g=ctx.createLinearGradient(0,y1,0,y2);
      for(const [y,c] of colors)g.addColorStop(y,c);
      return g;
    }
    function haze(x,y,rx,ry,stops){
      ctx.save();ctx.translate(x,y);ctx.scale(rx,ry);
      const g=ctx.createRadialGradient(0,0,0,0,0,1);
      for (const [p,col] of stops)g.addColorStop(p,col);
      fill(g,-1,-1,2,2);ctx.restore();
    }
    fill(grad(0,horizon,[[0,'#0b1b38'],[.32,'#243c68'],[.56,'#456197'],[.73,'#8697c6'],[.87,'#d3b4c1'],[1,'#ffbf99']]));
    haze(.5*w,.59*h,Math.max(w*.51,320),.29*h,[[0,'#ffcb91'],[.29,'#ffb283ae'],[.6,'#ffbca238'],[1,'#ffa67400']]);
    haze(.25*w,0,w*.59,h*.45,[[0,'#4166943b'],[1,'#41669400']]);
    // A sparse field of stars with an uncluttered centre for the instructions.
    for(let i=0;i<w*h/2450;i++){
      const x=w*rnd(),y=h*.48*rnd();
      const fade=(1-y/(h*.5))*.91*(Math.abs(x/w-.5)<.23 && y/h>.12 ? .32:1);
      const r=.3+Math.pow(rnd(),4)*1.1;
      ctx.beginPath();ctx.arc(x,y,r,0,2*Math.PI);ctx.fillStyle='rgba(242,243,255,'+fade*(.36+.62*rnd())+')';ctx.fill();
      if(r>1.24 && y<h*.32) haze(x,y,6,6,[[0,'#e4ecff35'],[1,'#bcdfff00']]);
    }
    // Wisps of high cloud lit from below.
    for(let j=0;j<12;j++){
      const left=j%2, px=w*(left?rnd()*.33:1-.33*rnd()),py=h*(.373+rnd()*.17);
      for(let i=0;i<13;i++){
        const dx=(rnd()-.5)*w*.24;
        haze(px+dx,py+dx*(left?.033:-.03)+(rnd()-.5)*h*.009, w*(.009+rnd()*.115),h*(.001+rnd()*.0038),[[0,'#ffd5bd22'],[1,'#ffc4ad00']]);
      }
    }
    function tree(x,y,r){
      const a=.14+.12*rnd(), bend=(rnd()-.5)*r*.08;
      ctx.beginPath();ctx.moveTo(x,y-r);
      for (const dir of [1,-1]) {
        ctx.moveTo(x,y-r);
        for(let k=1;k<=12;k++){
          const t=k/13, dx=(.45+.6*rnd())*a*r*t*dir, cx=x+bend*t;
          ctx.lineTo(cx+dx*.48,y-r+t*r-r*.06);
          ctx.lineTo(cx+dx,y-r+t*r);
          ctx.lineTo(cx+dx*.49,y-r+t*r-r*.014);
        }
        ctx.lineTo(x+bend,y+r*.03);ctx.lineTo(x-bend*.3,y+r*.02);ctx.closePath();
      }
      ctx.fill();
    }
    function ridge(points, top,bottom,noise,treeSize=0) {
      const vals=new Float32Array(Math.ceil(w)+1);
      for(let j=1;j<points.length;j++){
        const x0=points[j-1][0]*w,x1=points[j][0]*w;
        for(let x=Math.ceil(x0);x<=Math.min(Math.ceil(w),Math.ceil(x1));x++)
          vals[x]=h*(points[j-1][1]+(points[j][1]-points[j-1][1])*(x-x0)/(x1-x0));
      }
      for (let step=61*unit,m=noise;step>.55;step*=.49,m*=.59) {
        let a=rnd()-.5,b=rnd()-.5;
        for(let x=0;x<vals.length;x++){
          if(x%step<1){a=b;b=rnd()-.5;}
          vals[x]+=(a+(b-a)*(x%step)/step)*m*unit;
        }
      }
      ctx.fillStyle=grad(.385*h,horizon,[[0,top],[1,bottom]]);
      ctx.beginPath();ctx.moveTo(0,horizon+1);
      for(let x=0;x<vals.length;x++)ctx.lineTo(x,vals[x]);
      ctx.lineTo(w,horizon+1);ctx.closePath();ctx.fill();
      if(treeSize)for(let x=0;x<w;x+=.45+rnd()*treeSize*.08*unit){
        if(vals[Math.floor(x)]>horizon) continue;
        const height=treeSize*(.25+.85*rnd())*unit;
        tree(x,vals[Math.floor(x)]+height*.24,height);
      }
    }
    ridge([[0,.47],[.115,.431],[.22,.49],[.292,.494],[.369,.528],[.394,.518],[.455,.56],[.535,.568],[.616,.51],[.645,.524],[.735,.459],[.756,.47],[.81,.422],[.94,.48],[1,.4]],'#747ead','#d5a8ac',18);
    ridge([[0,.37],[.048,.391],[.111,.458],[.16,.446],[.26,.513],[.297,.521],[.346,.552],[.435,.573],[.526,.59],[.663,.535],[.706,.531],[.861,.425],[.913,.461],[1,.397]],'#4b6196','#9b89a6',14);
    ridge([[0,.45],[.064,.456],[.12,.498],[.215,.524],[.317,.575],[.397,.584],[.44,.606],[.6,.613],[.667,.574],[.764,.546],[.81,.51],[.89,.497],[1,.43]],'#384b79','#6e7092',9,5);
    haze(.5*w,.589*h,w*.49,h*.052,[[0,'#ffcea97a'],[1,'#edb6ae00']]);
    ridge([[0,.426],[.115,.51],[.185,.537],[.235,.571],[.325,.595],[.396,.611],[.59,.62],[.69,.603],[.742,.574],[.833,.546],[.948,.466],[1,.46]],'#263c67','#404e74',8,11);
    ridge([[0,.49],[.062,.525],[.157,.565],[.208,.585],[.245,.608],[.774,.62],[.836,.592],[.88,.556],[.948,.554],[1,.501]],'#142b50','#233754',6,19);
    // Reflect the drawing in a series of horizontal strips, then deepen the water.
    const start=Math.round(horizon*H/h);
    ctx.save();ctx.resetTransform();
    for(let y=start;y<H;y++){
      const t=(y-start)/(H-start), offset=Math.round((rnd()-.5)*(3+58*t)*scale);
      const srcY=Math.max(0,Math.min(start-1,Math.floor(start-(y-start)*.93+(rnd()-.5)*(2+30*t))));
      ctx.drawImage(lake,0,srcY,W,1,offset-25*scale,y,W+50*scale,1);
    }
    ctx.restore();
    fill(grad(horizon,h,[[0,'#384e7a51'],[.16,'#263d64ab'],[.44,'#142b50e8'],[1,'#071731']]),0,horizon,w,h);
    for(let i=0;i<w*1.85;i++){
      const t=rnd(),x=rnd()*w, y=horizon+t*(h-horizon),l=(.002+.036*rnd())*w;
      fill('rgba(166,184,217,'+(.025+.14*rnd())*(1-.87*t)+')',x,y,l,.2+rnd()*.85);
    }
    for(let i=0;i<500;i++){
      const t=rnd(), y=horizon+t*t*(h-horizon)*.88;
      const width=unit*(45+120*t),x=w/2+(rnd()+rnd()-1)*width;
      const dx=unit*(2+Math.pow(rnd(),2)*(40-25*t));
      fill('rgba(255,222,178,'+(.1+.6*rnd())*(1-t)**1.8+')',x-dx/2,y,dx,.3+rnd()*1.2);
    }
    // Tree-lined headlands frame the water.
    function shore(right,depth,n,color) {
      ctx.save();if(right){ctx.translate(w,0);ctx.scale(-1,1)}
      const reach=w*(right?.19:.168)*depth;
      const base=h*(.615+.115*(1-depth));
      ctx.fillStyle=color;
      ctx.beginPath();ctx.moveTo(0,base);ctx.lineTo(reach,base);
      for(let x=reach;x>=0;x--)ctx.lineTo(x,base+h*.076*(1-x/reach)**1.55);
      ctx.closePath();ctx.fill();
      for(let x=-5;x<reach;x+=.72+unit*rnd()*n*.04){
        const k=1-x/reach, sz=(3+n*k**1.2*(.36+.65*rnd()))*unit;
        const y=base+(rnd()-.6)*sz*.06;
        tree(x,y,sz);
        ctx.save();ctx.globalAlpha=.37;ctx.translate(x,y);ctx.scale(1,-.84);tree(0,0,sz);ctx.restore();
      }
      ctx.restore();
    }
    for(const side of [true,false]){
      shore(side,1,85,'#152945');shore(side,.64,147,'#0e223f');shore(side,.32,210,'#0b1e38');
    }
    // A little paper texture keeps the sky from banding.
    const img=ctx.getImageData(0,0,W,H),d=img.data;
    for(let i=0;i<d.length;i+=4){const v=(rnd()-.5)*6;d[i]+=v;d[i+1]+=v;d[i+2]+=v;}
    ctx.putImageData(img,0,0);
  }
  new ResizeObserver(()=>{if(!scheduled){scheduled=true;requestAnimationFrame(draw)}}).observe(lake);
})();
