// 앱의 SkyRenderer와 같은 순서로 같은 셰이더를 그린다. preview.py 가 SRC, SHOTS, STARS, LINES, W, H 를 넣어 준다.
const shader = (gl, type, name) => { const s = gl.createShader(type); gl.shaderSource(s, '#version 300 es\nprecision highp float;\n' + SRC['common.glsl'] + SRC[name]); gl.compileShader(s);
  if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) { const e = document.createElement('pre'); e.textContent = name + '\n' + gl.getShaderInfoLog(s); document.body.appendChild(e); } return s; };
const program = (gl, v, f) => { const p = gl.createProgram(); gl.attachShader(p, shader(gl, gl.VERTEX_SHADER, v)); gl.attachShader(p, shader(gl, gl.FRAGMENT_SHADER, f)); gl.linkProgram(p); return p; };
const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
const gl = cv.getContext('webgl2', { antialias: false, preserveDrawingBuffer: true });
const P = { sky: program(gl, 'sky.vert', 'sky.frag'), star: program(gl, 'star.vert', 'star.frag'), line: program(gl, 'line.vert', 'line.frag'), moon: SRC['moon.frag'] && program(gl, 'moon.vert', 'moon.frag') };
const buf = d => { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(d), gl.STATIC_DRAW); return b; };
const quad = buf([-1, -1, 3, -1, -1, 3]), card = buf([-1, -1, 1, -1, -1, 1, 1, 1]), stars = buf(STARS), lines = buf(LINES);
const attr = (b, stride, ...sizes) => { gl.bindBuffer(gl.ARRAY_BUFFER, b); let o = 0; sizes.forEach((n, i) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, n, gl.FLOAT, false, stride * 4, o * 4); o += n; }); for (let i = sizes.length; i < 4; i++) gl.disableVertexAttribArray(i); };
const tex = img => { const t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t); gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, img);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE); return t; };
const load = u => new Promise(r => { const i = new Image(); i.onload = () => r(i); i.src = u; });
addEventListener('unhandledrejection', e => { const p = document.createElement('pre'); p.textContent = e.reason; document.body.appendChild(p); });
(async () => {
  const milky = tex(await load(MILKY)), moon = MOON && tex(await load(MOON));
  for (const s of SHOTS) {
    gl.viewport(0, 0, W, H); gl.disable(gl.BLEND);
    const use = (p, extra) => { gl.useProgram(p); const u = Object.assign({}, s.u, extra); for (const k in u) { const l = gl.getUniformLocation(p, k), v = u[k]; if (!l) continue;
      if (Array.isArray(v)) v.length === 9 ? gl.uniformMatrix3fv(l, true, v) : v.length === 2 ? gl.uniform2fv(l, v) : gl.uniform3fv(l, v); else k.startsWith('uTex_') ? gl.uniform1i(l, v) : gl.uniform1f(l, v); } return p; };
    use(P.sky); gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, milky); gl.uniform1i(gl.getUniformLocation(P.sky, 'uMilky'), 0); attr(quad, 2, 2); gl.drawArrays(gl.TRIANGLES, 0, 3);
    gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE);
    use(P.line); attr(lines, 10, 3, 3, 4); gl.drawArrays(gl.TRIANGLES, 0, LINES.length / 10);
    use(P.star); attr(stars, 7, 3, 4); gl.drawArrays(gl.POINTS, 0, STARS.length / 7);
    if (s.planets.length) { use(P.star, { uToHorizon: s.ofDate }); attr(buf(s.planets), 7, 3, 4); gl.drawArrays(gl.POINTS, 0, s.planets.length / 7); }
    if (moon && P.moon) { use(P.moon, s.moon); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA); gl.bindTexture(gl.TEXTURE_2D, moon); gl.uniform1i(gl.getUniformLocation(P.moon, 'uDisc'), 0); attr(card, 2, 2); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); }
    const e = gl.getError(); if (e) throw 'GL ' + e; const c = document.createElement('canvas'); c.width = W; c.height = H; c.getContext('2d').drawImage(cv, 0, 0); document.body.appendChild(c);
  }
})();
