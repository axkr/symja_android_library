/**
 * symja_webgl.js
 *
 * Renders the JSON scene description that org.matheclipse.core.graphics.WebGLGraphics3D produces,
 * using Three.js. Requires three.module.js and OrbitControls.js to have been loaded and exposed as
 * window.THREE. Where the browser provides no WebGL, SoftwareRenderer draws the same scene.
 *
 * The converter decides everything: the visible range, where the
 * ticks go and what they read, which lights are installed. This file turns that into geometry and
 * keeps the parts that can only be known once the scene is on screen - how big a pixel is, which
 * box edges face the viewer - up to date as the camera moves.
 */
(function (global) {

    'use strict';

    /** One printer's point, as a fraction of the scene diagonal. Tuned so Thick reads as thick. */
    var POINT_TO_WORLD = 0.004;

    /**
     * Below this radius a line is drawn as a plain one pixel line rather than swept into a tube.
     * Set so that the default width stays a hairline and Thick becomes a tube.
     */
    var MIN_TUBE_RADIUS = 0.0025;

    /**
     * Light intensities arrive in units, where a light of colour c contributes c times
     * the cosine of the incidence angle. Three.js divides the diffuse term by pi, as a physically
     * normalised Lambert lobe does. Without it every default lit surface comes out at about a third of its
     * brightness, which reads as a muddy brown rather than the warm gold it should be.
     */
    var LIGHT_INTENSITY = Math.PI;

    // ------------------------------------------------------------------ maths

    function vec(array, offset) {
        var THREE = global.THREE;
        return new THREE.Vector3(array[offset], array[offset + 1], array[offset + 2]);
    }

    /** Resolve a size that the converter wrote either scaled or in points. */
    function resolveSize(el, name, diagonal, fallbackPoints) {
        var scaled = el[name + 'Scaled'];
        if (typeof scaled === 'number') {
            return scaled * diagonal;
        }
        var absolute = el[name];
        if (typeof absolute === 'number') {
            return absolute * diagonal * POINT_TO_WORLD;
        }
        return (fallbackPoints || 1) * diagonal * POINT_TO_WORLD;
    }

    function evaluateBSpline(t, degree, points, knots, weights) {
        var THREE = global.THREE;
        var d = degree, n = points.length / 3, k = -1;
        for (var i = d; i < knots.length - 1 - d; i++) {
            if (t >= knots[i] && t <= knots[i + 1]) { k = i; break; }
        }
        if (k === -1) k = knots.length - 2 - d;
        var v = [];
        for (var j = k - d; j <= k; j++) {
            var idx = j * 3;
            var w = weights ? weights[j] : 1.0;
            v.push([points[idx] * w, points[idx + 1] * w, points[idx + 2] * w, w]);
        }
        for (var r = 1; r <= d; r++) {
            for (var s = d; s >= r; s--) {
                var denom = knots[s + 1 + k - r] - knots[s + k - d];
                var alpha = denom === 0 ? 0 : (t - knots[s + k - d]) / denom;
                for (var x = 0; x < 4; x++) {
                    v[s][x] = (1.0 - alpha) * v[s - 1][x] + alpha * v[s][x];
                }
            }
        }
        var res = v[d];
        var rw = res[3] || 1;
        return new THREE.Vector3(res[0] / rw, res[1] / rw, res[2] / rw);
    }

    /**
     * The B-spline curve class, built the first time one is needed.
     *
     * <p>Three.js exports ES6 classes, which cannot be subclassed with the prototype idiom and
     * cannot be constructed without `new`, so the subclass has to be declared with `class` - and
     * it can only be declared once THREE is on the page.
     */
    var BSplineCurveClass = null;

    function bSplineCurveClass() {
        var THREE = global.THREE;
        if (BSplineCurveClass === null) {
            BSplineCurveClass = class extends THREE.Curve {
                constructor(degree, points, knots, weights) {
                    super();
                    this.degree = Math.max(1, degree || 3);
                    this.points = points || [];
                    this.knots = knots || [];
                    this.weights = weights;
                }
                getPoint(t, target) {
                    var d = this.degree;
                    var start = this.knots[d];
                    var end = this.knots[this.knots.length - 1 - d];
                    var u = start + t * (end - start);
                    var p = evaluateBSpline(u, d, this.points, this.knots, this.weights);
                    return target ? target.copy(p) : p;
                }
            };
        }
        return BSplineCurveClass;
    }

    function makeBSplineCurve(el) {
        var Class = bSplineCurveClass();
        return new Class(el.degree, el.points, el.knots, el.weights);
    }

    // -------------------------------------------------------------- materials

    /**
     * The primitives that enclose a volume, whose inside is never meant to be seen.
     *
     * <p>A tube is not among them: its ends are open, and culling its inside would show a hollow
     * gap to anyone looking down its axis.
     */
    var CLOSED_SOLIDS = {
        Sphere: true, Cylinder: true, Cone: true, Cuboid: true, Polyhedron: true
    };

    function surfaceMaterial(el) {
        var THREE = global.THREE;
        // A mathematical surface is a sheet and has to be lit from both sides, but a box or a
        // sphere is closed: drawing its interior as well means a translucent one is blended twice
        // over, which turns a half transparent bar into a muddy solid.
        // CapForm[None] leaves a cylinder or a cone open, and then its inside can be seen
        var closed = CLOSED_SOLIDS[el.type] === true && !el.openEnded;
        var params = {
            color: el.color,
            transparent: el.opacity < 1.0,
            opacity: typeof el.opacity === 'number' ? el.opacity : 1.0,
            side: closed ? THREE.FrontSide : THREE.DoubleSide,
            depthWrite: el.opacity >= 1.0,
            vertexColors: !!(el.vertexColors && el.vertexColors.length > 0),
            shininess: typeof el.specularExponent === 'number' ? el.specularExponent : 20,
            flatShading: false
        };
        var material = new THREE.MeshPhongMaterial(params);
        material.userData.closedSolid = closed;
        if (typeof el.specularity === 'number') {
            var s = Math.round(Math.max(0, Math.min(1, el.specularity)) * 255);
            material.specular = new THREE.Color((s << 16) | (s << 8) | s);
        } else {
            material.specular = new THREE.Color(0x111111);
        }
        if (typeof el.glow === 'number') {
            material.emissive = new THREE.Color(el.glow);
        }
        if (el.lights) { lightByItself(material, el); }
        if (el.type === 'Polygon') {
            // keeps the mesh overlay from z-fighting with the surface it outlines
            material.polygonOffset = true;
            material.polygonOffsetFactor = 1;
            material.polygonOffsetUnits = 1;
        }
        return material;
    }

    /**
     * Light a surface with the lights it carries itself instead of the ones of the scene.
     *
     * <p>They travel with the camera. The sRGB numbers of the colours are multiplied and added as
     * they are, and a sum above one is cut off for each channel, so a gold surface turns from
     * brown over orange to yellow. `SVGGraphics3D.shadeByOwnLights` and `SoftwareRenderer.light`
     * compute the same.
     */
    function lightByItself(material, el) {
        var THREE = global.THREE;
        var own = {
            ambient: new THREE.Vector3(), colors: [], directions: [],
            specularity: typeof el.specularity === 'number' ? el.specularity : 0x11 / 255
        };
        el.lights.forEach(function (light) {
            var color = new THREE.Vector3((light.color >> 16 & 255) / 255,
                (light.color >> 8 & 255) / 255, (light.color & 255) / 255);
            if (light.type === 'AmbientLight') {
                own.ambient.add(color);
            } else if (light.type === 'DirectionalLight' && light.position) {
                own.colors.push(color);
                own.directions.push(new THREE.Vector3(light.position[0], light.position[1],
                    light.position[2]).normalize());
            }
        });
        var count = own.colors.length;
        material.userData.ownLights = own;
        material.customProgramCacheKey = function () { return 'symja-own-lights-' + count; };
        material.onBeforeCompile = function (shader) {
            shader.uniforms.ownAmbient = { value: own.ambient };
            shader.uniforms.ownSpecularity = { value: own.specularity };
            var declarations = 'uniform vec3 ownAmbient;\nuniform float ownSpecularity;\n';
            var sum = '';
            if (count > 0) {
                shader.uniforms.ownColors = { value: own.colors };
                shader.uniforms.ownDirections = { value: own.directions };
                declarations += 'uniform vec3 ownColors[' + count + '];\n'
                    + 'uniform vec3 ownDirections[' + count + '];\n';
                sum = 'vec3 ownEye = isOrthographic ? vec3(0.0, 0.0, 1.0)'
                    + ' : normalize(vViewPosition);\n'
                    + 'for (int i = 0; i < ' + count + '; i++) {\n'
                    + '  float cosine = dot(normal, ownDirections[i]);\n'
                    + '  if (cosine > 0.0) {\n'
                    + '    float lobe = max(0.0, dot(normal, normalize(ownDirections[i] + ownEye)));\n'
                    + '    ownDiffuse += ownColors[i] * cosine;\n'
                    + '    ownHighlight += ownColors[i] * ownSpecularity * pow(lobe, shininess);\n'
                    + '  }\n'
                    + '}\n';
            }
            shader.fragmentShader = declarations + shader.fragmentShader.replace(
                '#include <opaque_fragment>',
                '{\nvec3 ownDiffuse = ownAmbient;\nvec3 ownHighlight = vec3(0.0);\n' + sum
                + 'vec3 ownColor = clamp(sRGBTransferOETF(vec4(diffuseColor.rgb, 1.0)).rgb'
                + ' * ownDiffuse + ownHighlight, 0.0, 1.0);\n'
                + 'outgoingLight = sRGBTransferEOTF(vec4(ownColor, 1.0)).rgb'
                + ' + totalEmissiveRadiance;\n}\n#include <opaque_fragment>');
        };
    }

    function lineMaterial(el, diagonal) {
        var THREE = global.THREE;
        var params = {
            color: el.color,
            transparent: el.opacity < 1.0,
            opacity: typeof el.opacity === 'number' ? el.opacity : 1.0,
            vertexColors: !!(el.vertexColors && el.vertexColors.length > 0)
        };
        if (el.dashing && el.dashing.length >= 2) {
            var unit = el.dashingScaled === false ? diagonal * POINT_TO_WORLD : diagonal;
            params.dashSize = Math.max(1e-6, el.dashing[0] * unit);
            params.gapSize = Math.max(1e-6, el.dashing[1] * unit);
            return new THREE.LineDashedMaterial(params);
        }
        return new THREE.LineBasicMaterial(params);
    }

    /**
     * The outline drawn around a face.
     *
     * <p>It follows the shape rather than the tessellation: `edgeAngle` is the dihedral angle
     * above which the join between two facets counts as a crease, so a box shows its twelve
     * edges, a cylinder the circles where its caps meet the barrel, and a sphere nothing at all.
     * An explicit `EdgeForm` lowers the angle to a hair above zero and the whole mesh appears.
     *
     * <p>The outline keeps its own opacity: `Opacity` tints a face and leaves the outline around
     * it alone, which is what makes `{Opacity[0], Cuboid[]}` a wireframe box.
     */
    function addOutline(mesh, geometry, el) {
        var THREE = global.THREE;
        if (!mesh || !el.showMesh) { return mesh; }
        var angle = typeof el.edgeAngle === 'number' ? el.edgeAngle : 30;
        var edges = new THREE.EdgesGeometry(geometry, angle);
        if (edges.getAttribute('position').count === 0) {
            edges.dispose();
            return mesh;
        }
        var color = typeof el.edgeColor === 'number' ? el.edgeColor : 0x333333;
        var opacity = typeof el.edgeOpacity === 'number' ? el.edgeOpacity : 1.0;
        mesh.add(new THREE.LineSegments(edges, new THREE.LineBasicMaterial({
            color: color, transparent: opacity < 1.0, opacity: opacity
        })));
        return mesh;
    }

    // ------------------------------------------------------------- primitives

    function buildPolygon(el) {
        var THREE = global.THREE;
        var geometry = new THREE.BufferGeometry();
        geometry.setAttribute('position', new THREE.Float32BufferAttribute(el.points, 3));
        if (el.vertexColors && el.vertexColors.length > 0) {
            // an attribute is read as linear light, the scene writes sRGB numbers
            geometry.setAttribute('color',
                new THREE.Float32BufferAttribute(el.vertexColors.map(decodeSRGB), 3));
        }
        if (el.indices) {
            geometry.setIndex(el.indices);
        }
        if (el.vertexNormals && el.vertexNormals.length === el.points.length) {
            // the converter supplies analytic normals for surfaces that have them, which shade
            // far better than normals averaged from the triangles
            geometry.setAttribute('normal', new THREE.Float32BufferAttribute(el.vertexNormals, 3));
        } else {
            // a surface without normals shows its flat faces, so they must not share their vertices:
            // the normals would be averaged over the faces around each of them
            if (geometry.getIndex()) { geometry = geometry.toNonIndexed(); }
            geometry.computeVertexNormals();
        }
        var material = surfaceMaterial(el);
        var mesh;
        if (typeof el.backColor === 'number') {
            // FaceForm[front, back] gives the two sides of a surface their own colour. One
            // material can only carry one, so the far side is drawn as a second mesh over the
            // same geometry, each material limited to the side it is meant for.
            material.side = THREE.FrontSide;
            mesh = new THREE.Mesh(geometry, material);
            var backMaterial = surfaceMaterial(el);
            backMaterial.color = new THREE.Color(el.backColor);
            backMaterial.side = THREE.BackSide;
            mesh.add(new THREE.Mesh(geometry, backMaterial));
        } else {
            mesh = new THREE.Mesh(geometry, material);
        }
        return addOutline(mesh, geometry, el);
    }

    /**
     * A polyline. WebGL cannot widen a line primitive, so anything the user asked to be thicker
     * than a hairline is swept into a tube instead; that is also what makes it catch the light the
     * way the surfaces around it do.
     */
    function buildPolylines(el, diagonal, group) {
        var THREE = global.THREE;
        var polylines = el.polylines || (el.points ? [el.points] : []);
        var radius = resolveSize(el, 'thickness', diagonal, 1) * 0.5;
        var asTube = radius >= MIN_TUBE_RADIUS * diagonal && !el.dashing;

        for (var i = 0; i < polylines.length; i++) {
            var flat = polylines[i];
            if (!flat || flat.length < 6) { continue; }
            var points = [];
            for (var j = 0; j < flat.length; j += 3) {
                points.push(new THREE.Vector3(flat[j], flat[j + 1], flat[j + 2]));
            }
            if (asTube) {
                var path = new THREE.CatmullRomCurve3(points, false, 'catmullrom', 0.0);
                var segments = Math.min(600, Math.max(points.length * 2, 8));
                var tube = new THREE.TubeGeometry(path, segments, radius, 8, false);
                var tubeMaterial = surfaceMaterial(el);
                if (el.onSurface) {
                    // a thick line lies half inside the surface it is drawn on; pulling it towards
                    // the camera keeps the faces from cutting ragged bites out of its edge
                    tubeMaterial.polygonOffset = true;
                    tubeMaterial.polygonOffsetFactor = -1;
                    tubeMaterial.polygonOffsetUnits = -1;
                }
                group.add(new THREE.Mesh(tube, tubeMaterial));
            } else {
                var geometry = new THREE.BufferGeometry().setFromPoints(points);
                var line = new THREE.Line(geometry, lineMaterial(el, diagonal));
                if (el.dashing) { line.computeLineDistances(); }
                group.add(line);
            }
        }
    }

    /**
     * Point markers.
     *
     * <p>A point is a round dot of a given size, and stays one however the box is proportioned, so
     * these are built in the unscaled frame with their positions carried across by hand. Leaving
     * them inside the group that BoxRatios scales stretches each dot by the same factor as the
     * axis: on a plot whose values span a hundredth of its domain, that turns every marker into a
     * streak running far outside the box.
     */
    function buildPoints(el, diagonal, group, scaleVector, tooltip) {
        var THREE = global.THREE;
        var flat = el.points || [];
        var count = Math.floor(flat.length / 3);
        if (count === 0) { return; }
        var radius = resolveSize(el, 'pointSize', diagonal, 3) * 0.5;
        var geometry = new THREE.SphereGeometry(radius, 12, 8);
        var material = surfaceMaterial(el);
        material.vertexColors = false;
        var mesh = new THREE.InstancedMesh(geometry, material, count);
        var matrix = new THREE.Matrix4();
        var position = new THREE.Vector3();
        var own = el.matrix && el.matrix.length === 16
            ? new THREE.Matrix4().fromArray(el.matrix) : null;
        var color = new THREE.Color();
        for (var i = 0; i < count; i++) {
            position.set(flat[i * 3], flat[i * 3 + 1], flat[i * 3 + 2]);
            if (own) { position.applyMatrix4(own); }
            position.multiply(scaleVector);
            matrix.makeTranslation(position.x, position.y, position.z);
            mesh.setMatrixAt(i, matrix);
            if (el.vertexColors && el.vertexColors.length >= (i + 1) * 3) {
                color.setRGB(el.vertexColors[i * 3], el.vertexColors[i * 3 + 1],
                    el.vertexColors[i * 3 + 2], THREE.SRGBColorSpace);
                mesh.setColorAt(i, color);
            }
        }
        mesh.instanceMatrix.needsUpdate = true;
        if (mesh.instanceColor) { mesh.instanceColor.needsUpdate = true; }
        if (tooltip) { mesh.userData.symjaTooltip = tooltip; }
        group.add(mesh);
    }

    function buildSpheres(el, diagonal, group) {
        var THREE = global.THREE;
        var flat = el.centers || [];
        var count = Math.floor(flat.length / 3);
        if (count === 0) { return; }
        // Sphere[c, Scaled[s]] is s of the scene diagonal, which only the finished scene knows
        var radius = typeof el.radiusScaled === 'number' ? el.radiusScaled * diagonal : el.radius;
        var geometry = new THREE.SphereGeometry(radius, 40, 30);
        var material = surfaceMaterial(el);
        if (count === 1) {
            var mesh = new THREE.Mesh(geometry, material);
            mesh.position.set(flat[0], flat[1], flat[2]);
            group.add(addOutline(mesh, geometry, el));
            return;
        }
        // a field of spheres is drawn as one instanced mesh, which carries a single geometry and
        // so cannot hold an outline per instance; a sphere has no crease to outline anyway
        var instanced = new THREE.InstancedMesh(geometry, material, count);
        var matrix = new THREE.Matrix4();
        for (var i = 0; i < count; i++) {
            matrix.makeTranslation(flat[i * 3], flat[i * 3 + 1], flat[i * 3 + 2]);
            instanced.setMatrixAt(i, matrix);
        }
        instanced.instanceMatrix.needsUpdate = true;
        group.add(instanced);
    }

    /** Orient a solid that is built along +Y onto the segment start..end. */
    function orientAlong(mesh, start, end) {
        var THREE = global.THREE;
        mesh.position.copy(start);
        var direction = end.clone().sub(start);
        if (direction.lengthSq() > 0) {
            mesh.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), direction.normalize());
        }
    }

    function buildCylinder(el) {
        var THREE = global.THREE;
        var start = vec(el.start, 0), end = vec(el.end, 0);
        var height = start.distanceTo(end);
        var geometry = new THREE.CylinderGeometry(el.radius, el.radius, height, 40, 1, !!el.openEnded);
        geometry.translate(0, height / 2, 0);
        var mesh = new THREE.Mesh(geometry, surfaceMaterial(el));
        orientAlong(mesh, start, end);
        return addOutline(mesh, geometry, el);
    }

    function buildCone(el) {
        var THREE = global.THREE;
        var start = vec(el.start, 0), end = vec(el.end, 0);
        var height = start.distanceTo(end);
        var geometry = new THREE.ConeGeometry(el.radius, height, 40, 1, !!el.openEnded);
        geometry.translate(0, height / 2, 0);
        var mesh = new THREE.Mesh(geometry, surfaceMaterial(el));
        orientAlong(mesh, start, end);
        return addOutline(mesh, geometry, el);
    }

    function buildCuboid(el) {
        var THREE = global.THREE;
        var w = el.max[0] - el.min[0];
        var h = el.max[1] - el.min[1];
        var d = el.max[2] - el.min[2];
        var geometry = new THREE.BoxGeometry(w, h, d);
        var mesh = new THREE.Mesh(geometry, surfaceMaterial(el));
        mesh.position.set(el.min[0] + w / 2, el.min[1] + h / 2, el.min[2] + d / 2);
        return addOutline(mesh, geometry, el);
    }

    function buildPolyhedron(el) {
        var THREE = global.THREE;
        var r = el.scale || 1;
        var geometry;
        switch (el.kind) {
            case 'Tetrahedron': geometry = new THREE.TetrahedronGeometry(r); break;
            case 'Octahedron': geometry = new THREE.OctahedronGeometry(r); break;
            case 'Dodecahedron': geometry = new THREE.DodecahedronGeometry(r); break;
            case 'Icosahedron': geometry = new THREE.IcosahedronGeometry(r); break;
            default: geometry = new THREE.BoxGeometry(2 * r, 2 * r, 2 * r); break;
        }
        var mesh = new THREE.Mesh(geometry, surfaceMaterial(el));
        mesh.position.set(el.center[0], el.center[1], el.center[2]);
        return addOutline(mesh, geometry, el);
    }

    function buildTube(el) {
        var THREE = global.THREE;
        var path = null;
        if (el.pathType === 'BSpline') {
            path = makeBSplineCurve(el);
        } else {
            var flat = (el.polylines && el.polylines[0]) || el.points || [];
            var points = [];
            for (var i = 0; i < flat.length; i += 3) {
                points.push(new THREE.Vector3(flat[i], flat[i + 1], flat[i + 2]));
            }
            if (points.length > 1) {
                path = new THREE.CatmullRomCurve3(points, !!el.closed);
            }
        }
        if (!path) { return null; }
        var geometry = new THREE.TubeGeometry(path, 128, el.radius, 16, !!el.closed);
        // a tube is one smooth surface: the seams between its facets are no edges, and the rims of
        // an open one would show as a dark ring wherever its ends meet
        return new THREE.Mesh(geometry, surfaceMaterial(el));
    }

    function buildCurve(el, diagonal, group, curve) {
        var THREE = global.THREE;
        var points = curve.getPoints(128);
        var radius = resolveSize(el, 'thickness', diagonal, 1) * 0.5;
        if (radius >= MIN_TUBE_RADIUS * diagonal && !el.dashing) {
            var tube = new THREE.TubeGeometry(curve, 128, radius, 8, false);
            group.add(new THREE.Mesh(tube, surfaceMaterial(el)));
            return;
        }
        var geometry = new THREE.BufferGeometry().setFromPoints(points);
        var line = new THREE.Line(geometry, lineMaterial(el, diagonal));
        if (el.dashing) { line.computeLineDistances(); }
        group.add(line);
    }

    function buildBezier(el, diagonal, group) {
        var THREE = global.THREE;
        var flat = el.points || [];
        var points = [];
        for (var i = 0; i < flat.length; i += 3) {
            points.push(new THREE.Vector3(flat[i], flat[i + 1], flat[i + 2]));
        }
        if (points.length < 2) { return; }
        var curve;
        if (points.length === 3) {
            curve = new THREE.QuadraticBezierCurve3(points[0], points[1], points[2]);
        } else if (points.length >= 4) {
            curve = new THREE.CubicBezierCurve3(points[0], points[1], points[2], points[3]);
        } else {
            curve = new THREE.LineCurve3(points[0], points[1]);
        }
        buildCurve(el, diagonal, group, curve);
    }

    /** A line with a cone at the tip, sized as a fraction of the scene. */
    function buildArrow(el, diagonal, group) {
        var THREE = global.THREE;
        buildPolylines(el, diagonal, group);
        var polylines = el.polylines || [];
        var headSize = (typeof el.arrowheadSize === 'number' ? el.arrowheadSize : 0.04) * diagonal;
        if (headSize <= 0) { return; }
        for (var i = 0; i < polylines.length; i++) {
            var flat = polylines[i];
            if (!flat || flat.length < 6) { continue; }
            var tip = vec(flat, flat.length - 3);
            var previous = vec(flat, flat.length - 6);
            var direction = tip.clone().sub(previous);
            if (direction.lengthSq() === 0) { continue; }
            direction.normalize();
            var geometry = new THREE.ConeGeometry(headSize * 0.35, headSize, 20);
            geometry.translate(0, -headSize / 2, 0);
            var cone = new THREE.Mesh(geometry, surfaceMaterial(el));
            cone.position.copy(tip);
            cone.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), direction);
            group.add(cone);
        }
    }

    // ------------------------------------------------------------------- text

    /**
     * A text sprite whose size stays constant on screen draws labels in 3D.
     * The device pixel ratio is baked into the canvas so the glyphs stay sharp when zoomed.
     */
    function makeTextSprite(text, options) {
        var THREE = global.THREE;
        var fontSize = options.fontSize || 12;
        var ratio = Math.min(global.devicePixelRatio || 1, 3);
        var scale = 3 * ratio;
        var canvas = document.createElement('canvas');
        var ctx = canvas.getContext('2d');
        var font = (options.fontStyle || 'normal') + ' ' + (options.fontWeight || 'normal') + ' '
            + (fontSize * scale) + 'px ' + (options.fontFamily || 'Arial, sans-serif');
        // A tick on a log axis reads 10^n. It is set as a superscript rather than printed with
        // a caret, the same way the 2D axes write it.
        var power = /^10\^(-?\d+)$/.exec(text);
        var base = power ? '10' : text;
        var exponent = power ? power[1] : '';
        var superFont = (options.fontStyle || 'normal') + ' ' + (options.fontWeight || 'normal')
            + ' ' + Math.round(fontSize * scale * 0.7) + 'px '
            + (options.fontFamily || 'Arial, sans-serif');

        ctx.font = font;
        var baseWidth = Math.max(1, Math.ceil(ctx.measureText(base).width));
        var width = baseWidth;
        if (power) {
            ctx.font = superFont;
            width += Math.ceil(ctx.measureText(exponent).width);
        }
        canvas.width = width + 4 * scale;
        canvas.height = Math.ceil(fontSize * scale * (power ? 1.6 : 1.4));

        ctx.textBaseline = 'middle';
        ctx.fillStyle = options.color || '#000000';
        ctx.font = font;
        var baseline = power ? canvas.height * 0.62 : canvas.height / 2;
        ctx.fillText(base, 2 * scale, baseline);
        if (power) {
            ctx.font = superFont;
            ctx.fillText(exponent, 2 * scale + baseWidth, baseline - fontSize * scale * 0.35);
        }

        var texture = new THREE.CanvasTexture(canvas);
        texture.minFilter = THREE.LinearFilter;
        var material = new THREE.SpriteMaterial({
            map: texture, transparent: true, depthTest: options.depthTest !== false,
            sizeAttenuation: false
        });
        var sprite = new THREE.Sprite(material);
        sprite.userData.pixelWidth = canvas.width / scale;
        sprite.userData.pixelHeight = canvas.height / scale;
        return sprite;
    }

    /**
     * Size every constant-size sprite for the current viewport.
     *
     * <p>A sprite with sizeAttenuation off is sized in view units that three.js multiplies by the
     * view depth, so what reaches the screen is the scale times the projection's vertical factor,
     * over the two units of clip space that the viewport height covers. Skipping that factor made
     * every tick label about one and a half times too big, and by an amount that changed with the
     * field of view.
     */
    function updateSpriteScales(sprites, height, camera) {
        var projection = camera.projectionMatrix.elements[5];
        if (!(projection > 0)) { projection = 1; }
        for (var i = 0; i < sprites.length; i++) {
            var sprite = sprites[i];
            var h = 2 * (sprite.userData.pixelHeight / height) / projection;
            var w = h * sprite.userData.pixelWidth / sprite.userData.pixelHeight;
            sprite.scale.set(w, h, 1);
        }
    }

    function cssColor(value, fallback) {
        if (typeof value !== 'number') { return fallback; }
        return '#' + ('000000' + value.toString(16)).slice(-6);
    }

    // ----------------------------------------------------- without WebGL

    /** sRGB bytes for linear light in steps of 1/4095, three.js's output encoding. */
    var SRGB = null;

    function srgbTable() {
        if (SRGB === null) {
            SRGB = new Uint8Array(4096);
            for (var i = 0; i < 4096; i++) {
                var c = i / 4095;
                SRGB[i] = Math.round(255 * (c <= 0.0031308 ? 12.92 * c
                    : 1.055 * Math.pow(c, 1 / 2.4) - 0.055));
            }
        }
        return SRGB;
    }

    /** Numbers per vertex: position and normal in the camera's frame, then the colour. */
    var STRIDE = 9;

    /** A triangle with a longer edge than this, in CSS pixels, is split before it is lit. */
    var MAX_LIT_EDGE = 40;

    /** Lines are drawn this fraction of their distance nearer, so that they clear their surface. */
    var LINE_BIAS = 0.003;

    /** Of two lines this close in depth the later one shows: an axis lies on an edge of the box. */
    var SAME_DEPTH = 1e-6;

    /** How long the camera has to rest before the picture is drawn again at full quality. */
    var REST_MILLIS = 120;

    /**
     * Draws a scene without WebGL, on the processor and into an ordinary 2D canvas.
     *
     * <p>A browser may refuse WebGL altogether - hardware acceleration is off, or it does not trust
     * the graphics driver - and every 3D graphic on the page is lost with it. This class stands in
     * for THREE.WebGLRenderer in that case: it has the few members buildScene uses, takes the
     * same scene and lights it with the same formulas, so everything else, the turning of the
     * scene and the tooltips included, does not notice the difference.
     *
     * <p>Every pixel keeps the depth of what it shows, so surfaces that cut through one another
     * come out right. What it leaves out is what the scenes built here do not contain: textures on
     * surfaces, shadows, environment maps. The light is worked out at the corners of small
     * triangles rather than at every pixel. While the camera moves the picture is drawn at half
     * the resolution, and once more at the full one when it rests.
     *
     * <p>Nothing is ever read back from a canvas: a browser that protects against fingerprinting
     * answers that with noise.
     */
    function SoftwareRenderer() {
        this.domElement = document.createElement('canvas');
        this.domElement.style.display = 'block';
        this.isSoftwareRenderer = true;
        this.localClippingEnabled = false;
        this.pixelRatio = 1;
        this.width = 300;
        this.height = 150;
        this.shownCamera = null;
        this.movedAt = 0;
        this.fine = false;
        this.buffer = document.createElement('canvas');
        this.scratch = document.createElement('canvas');
        this.mask = document.createElement('canvas');
    }

    /**
     * Whether two matrices show the same picture. The controls work the camera out anew for every
     * frame, and the last digits differ each time although nobody touched it.
     */
    function sameMatrix(a, b) {
        var largest = 0, difference = 0;
        for (var i = 0; i < 16; i++) {
            largest = Math.max(largest, Math.abs(a[i]));
            difference = Math.max(difference, Math.abs(a[i] - b[i]));
        }
        return difference <= 1e-6 * largest;
    }

    SoftwareRenderer.prototype.setPixelRatio = function (ratio) {
        this.pixelRatio = ratio;
    };

    SoftwareRenderer.prototype.setSize = function (width, height) {
        this.width = Math.max(1, Math.floor(width));
        this.height = Math.max(1, Math.floor(height));
        this.domElement.width = Math.max(1, Math.floor(this.width * this.pixelRatio));
        this.domElement.height = Math.max(1, Math.floor(this.height * this.pixelRatio));
        this.domElement.style.width = this.width + 'px';
        this.domElement.style.height = this.height + 'px';
        this.shownCamera = null;
    };

    SoftwareRenderer.prototype.dispose = function () {
        this.pixels = this.depth = this.image = null;
        this.shownCamera = null;
    };

    /** There is no context to give back. */
    SoftwareRenderer.prototype.forceContextLoss = function () { };

    /**
     * Draw the scene, unless the picture already shows it. The scenes built here only change
     * together with the camera or the size, so an unmoved camera costs nothing.
     */
    SoftwareRenderer.prototype.render = function (scene, camera) {
        scene.updateMatrixWorld();
        if (camera.parent === null) { camera.updateMatrixWorld(); }
        var shown = this.shownCamera;
        var now = Date.now();
        var fine;
        if (shown === null) {
            fine = true;
        } else if (!sameMatrix(shown[0], camera.matrixWorldInverse.elements)
            || !sameMatrix(shown[1], camera.projectionMatrix.elements)) {
            this.movedAt = now;
            fine = false;
        } else if (!this.fine && now - this.movedAt >= REST_MILLIS) {
            fine = true;
        } else {
            return;
        }
        this.shownCamera = [camera.matrixWorldInverse.elements.slice(),
            camera.projectionMatrix.elements.slice()];
        this.fine = fine;
        this.draw(scene, camera, fine ? 2 : 1);
    };

    SoftwareRenderer.prototype.draw = function (scene, camera, quality) {
        var w = this.w = this.width * quality;
        var h = this.h = this.height * quality;
        if (!this.pixels || this.pixels.length !== w * h) {
            this.buffer.width = w;
            this.buffer.height = h;
            this.image = this.buffer.getContext('2d').createImageData(w, h);
            this.pixels = new Uint32Array(this.image.data.buffer);
            this.bytes = this.image.data;
            this.depth = new Float32Array(w * h);
        }
        this.quality = quality;
        // a hairline is one pixel of the finished picture
        this.lineWidth = Math.max(1, Math.round(quality / this.pixelRatio));
        this.camera = camera;
        this.view = camera.matrixWorldInverse.elements;
        this.projection = camera.projectionMatrix.elements;
        this.translucent = [];

        var background = scene.background ? scene.background.getHex() : 0xffffff;
        var fill = new Uint8Array([background >> 16 & 255, background >> 8 & 255, background & 255, 255]);
        this.pixels.fill(new Uint32Array(fill.buffer)[0]);
        this.depth.fill(Infinity);

        this.collectLights(scene);
        var sprites = [];
        var self = this;
        scene.traverseVisible(function (object) {
            if (object.isSprite) {
                sprites.push(object);
            } else if (object.isMesh) {
                self.drawMesh(object);
            } else if (object.isLine) {
                self.drawLine(object);
            }
        });

        // what can be seen through is laid over the rest from back to front
        var list = this.translucent;
        list.sort(function (a, b) { return a.z - b.z; });
        for (var i = 0; i < list.length; i++) {
            if (list[i].c) {
                this.fillTriangle(list[i].a, list[i].b, list[i].c, list[i].material);
            } else {
                this.strokeSegment(list[i].a, list[i].b, list[i].material);
            }
        }
        this.translucent = [];

        this.buffer.getContext('2d').putImageData(this.image, 0, 0);
        var canvas = this.domElement;
        var ctx = canvas.getContext('2d');
        ctx.imageSmoothingEnabled = true;
        ctx.drawImage(this.buffer, 0, 0, canvas.width, canvas.height);
        for (var s = 0; s < sprites.length; s++) { this.drawSprite(ctx, sprites[s]); }
    };

    /** Read the lights into plain numbers in the camera's frame. */
    SoftwareRenderer.prototype.collectLights = function (scene) {
        var THREE = global.THREE;
        var view = this.camera.matrixWorldInverse;
        var ambient = this.ambient = [0, 0, 0];
        var lights = this.lights = [];
        scene.traverseVisible(function (light) {
            if (!light.isLight) { return; }
            var r = light.color.r * light.intensity;
            var g = light.color.g * light.intensity;
            var b = light.color.b * light.intensity;
            if (light.isAmbientLight) {
                ambient[0] += r;
                ambient[1] += g;
                ambient[2] += b;
                return;
            }
            var at = new THREE.Vector3().setFromMatrixPosition(light.matrixWorld);
            var entry = { r: r, g: g, b: b, positional: !light.isDirectionalLight };
            if (light.target) {
                var aim = at.clone()
                    .sub(new THREE.Vector3().setFromMatrixPosition(light.target.matrixWorld))
                    .transformDirection(view);
                entry.dx = aim.x;
                entry.dy = aim.y;
                entry.dz = aim.z;
            }
            if (entry.positional) {
                at.applyMatrix4(view);
                entry.x = at.x;
                entry.y = at.y;
                entry.z = at.z;
                entry.distance = light.distance;
                entry.decay = light.decay;
                entry.spot = !!light.isSpotLight;
                if (entry.spot) {
                    entry.coneCos = Math.cos(light.angle);
                    entry.penumbraCos = Math.cos(light.angle * (1 - light.penumbra));
                }
            }
            lights.push(entry);
        });
    };

    /**
     * Replace the surface colour of a vertex by the light that reaches the viewer from it, with
     * the Lambert and Blinn-Phong terms of three.js's MeshPhongMaterial.
     */
    SoftwareRenderer.prototype.light = function (v, o, material) {
        var nx = v[o + 3], ny = v[o + 4], nz = v[o + 5];
        var length = Math.sqrt(nx * nx + ny * ny + nz * nz) || 1;
        nx /= length; ny /= length; nz /= length;
        var ex = 0, ey = 0, ez = 1;
        if (!this.camera.isOrthographicCamera) {
            length = Math.sqrt(v[o] * v[o] + v[o + 1] * v[o + 1] + v[o + 2] * v[o + 2]) || 1;
            ex = -v[o] / length; ey = -v[o + 1] / length; ez = -v[o + 2] / length;
        }
        if (material.userData.ownLights) {
            lightVertexByItself(v, o, material, nx, ny, nz, ex, ey, ez);
            return;
        }
        var dr = this.ambient[0], dg = this.ambient[1], db = this.ambient[2];
        var sr = 0, sg = 0, sb = 0;
        var specular = material.specular, shininess = material.shininess;
        for (var i = 0; i < this.lights.length; i++) {
            var light = this.lights[i];
            var lx = light.dx, ly = light.dy, lz = light.dz, strength = 1;
            if (light.positional) {
                lx = light.x - v[o]; ly = light.y - v[o + 1]; lz = light.z - v[o + 2];
                var distance = Math.sqrt(lx * lx + ly * ly + lz * lz) || 1e-12;
                lx /= distance; ly /= distance; lz /= distance;
                strength = 1 / Math.max(Math.pow(distance, light.decay), 0.01);
                if (light.distance > 0) {
                    var reach = Math.max(0, 1 - Math.pow(distance / light.distance, 4));
                    strength *= reach * reach;
                }
                if (light.spot) {
                    var t = (lx * light.dx + ly * light.dy + lz * light.dz - light.coneCos)
                        / ((light.penumbraCos - light.coneCos) || 1e-12);
                    t = Math.max(0, Math.min(1, t));
                    strength *= t * t * (3 - 2 * t);
                }
            }
            var cosine = (nx * lx + ny * ly + nz * lz) * strength;
            if (!(cosine > 0)) { continue; }
            var r = light.r * cosine, g = light.g * cosine, b = light.b * cosine;
            dr += r; dg += g; db += b;
            var hx = lx + ex, hy = ly + ey, hz = lz + ez;
            length = Math.sqrt(hx * hx + hy * hy + hz * hz) || 1;
            var dotNH = Math.max(0, Math.min(1, (nx * hx + ny * hy + nz * hz) / length));
            var dotVH = Math.max(0, Math.min(1, (ex * hx + ey * hy + ez * hz) / length));
            var fresnel = Math.pow(2, (-5.55473 * dotVH - 6.98316) * dotVH);
            var lobe = 0.25 * (shininess * 0.5 + 1) * Math.pow(dotNH, shininess);
            sr += r * lobe * (specular.r * (1 - fresnel) + fresnel);
            sg += g * lobe * (specular.g * (1 - fresnel) + fresnel);
            sb += b * lobe * (specular.b * (1 - fresnel) + fresnel);
        }
        var emissive = material.emissive;
        v[o + 6] = (v[o + 6] * dr + sr) / Math.PI + emissive.r;
        v[o + 7] = (v[o + 7] * dg + sg) / Math.PI + emissive.g;
        v[o + 8] = (v[o + 8] * db + sb) / Math.PI + emissive.b;
    };

    function encodeSRGB(c) {
        return c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1 / 2.4) - 0.055;
    }

    function decodeSRGB(c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** The light from a vertex of a surface with its own lights, see `lightByItself`. */
    function lightVertexByItself(v, o, material, nx, ny, nz, ex, ey, ez) {
        var own = material.userData.ownLights;
        var diffuse = own.ambient.toArray();
        var highlight = [0, 0, 0];
        for (var i = 0; i < own.colors.length; i++) {
            var l = own.directions[i];
            var cosine = nx * l.x + ny * l.y + nz * l.z;
            if (!(cosine > 0)) { continue; }
            var hx = l.x + ex, hy = l.y + ey, hz = l.z + ez;
            var length = Math.sqrt(hx * hx + hy * hy + hz * hz) || 1;
            var lobe = own.specularity * Math.pow(
                Math.max(0, (nx * hx + ny * hy + nz * hz) / length), material.shininess);
            var color = own.colors[i].toArray();
            for (var k = 0; k < 3; k++) {
                diffuse[k] += color[k] * cosine;
                highlight[k] += color[k] * lobe;
            }
        }
        var emissive = material.emissive.toArray();
        for (k = 0; k < 3; k++) {
            var shade = encodeSRGB(Math.max(0, v[o + 6 + k])) * diffuse[k] + highlight[k];
            v[o + 6 + k] = decodeSRGB(Math.max(0, Math.min(1, shade))) + emissive[k];
        }
    }

    /** The half spaces to keep, in the camera's frame: near, far and the material's own planes. */
    SoftwareRenderer.prototype.clipPlanes = function (material) {
        var p = this.projection;
        var planes = [
            [p[3] + p[2], p[7] + p[6], p[11] + p[10], p[15] + p[14]],
            [p[3] - p[2], p[7] - p[6], p[11] - p[10], p[15] - p[14]]
        ];
        var own = this.localClippingEnabled ? material.clippingPlanes : null;
        for (var i = 0; own && i < own.length; i++) {
            var plane = own[i].clone().applyMatrix4(this.camera.matrixWorldInverse);
            planes.push([plane.normal.x, plane.normal.y, plane.normal.z, plane.constant]);
        }
        return planes;
    };

    /** Cut a convex polygon, or an open run of two points, down to the half spaces. */
    function clipVertices(vertices, planes, open) {
        for (var p = 0; p < planes.length && vertices.length > 0; p++) {
            var plane = planes[p];
            var kept = null;
            var distances = [];
            for (var i = 0; i < vertices.length; i++) {
                var v = vertices[i];
                distances.push(plane[0] * v[0] + plane[1] * v[1] + plane[2] * v[2] + plane[3]);
                if (distances[i] < 0) { kept = kept || []; }
            }
            if (kept === null) { continue; }
            for (i = 0; i < vertices.length; i++) {
                var j = (i + 1) % vertices.length;
                if (distances[i] >= 0) { kept.push(vertices[i]); }
                if (distances[i] < 0 !== distances[j] < 0 && !(open && j === 0)) {
                    kept.push(mix(vertices[i], vertices[j],
                        distances[i] / (distances[i] - distances[j])));
                }
            }
            vertices = kept;
        }
        return vertices;
    }

    function mix(a, b, t) {
        var result = new Array(a.length);
        for (var i = 0; i < a.length; i++) { result[i] = a[i] + (b[i] - a[i]) * t; }
        return result;
    }

    /** A vertex on the screen, as x, y, depth and colour; bias draws it nearer to the viewer. */
    SoftwareRenderer.prototype.project = function (v, bias) {
        var p = this.projection;
        var x = v[0], y = v[1], z = v[2];
        var w = p[3] * x + p[7] * y + p[11] * z + p[15];
        var sx = (p[0] * x + p[4] * y + p[8] * z + p[12]) / w;
        var sy = (p[1] * x + p[5] * y + p[9] * z + p[13]) / w;
        if (bias) {
            z *= 1 - bias;
            w = p[3] * x + p[7] * y + p[11] * z + p[15];
        }
        var depth = (p[2] * x + p[6] * y + p[10] * z + p[14]) / w;
        return [(sx + 1) * 0.5 * this.w, (1 - sy) * 0.5 * this.h, depth,
            v[STRIDE - 3], v[STRIDE - 2], v[STRIDE - 1]];
    };

    SoftwareRenderer.prototype.drawMesh = function (mesh) {
        var material = mesh.material;
        if (Array.isArray(material)) { material = material[0]; }
        if (!material || !material.visible || (material.transparent && material.opacity <= 0)) {
            return;
        }
        if (!mesh.isInstancedMesh) {
            this.drawInstance(mesh.geometry, material, mesh.matrixWorld, null);
            return;
        }
        var THREE = global.THREE;
        var own = new THREE.Matrix4(), world = new THREE.Matrix4(), tint = new THREE.Color();
        for (var i = 0; i < mesh.count; i++) {
            mesh.getMatrixAt(i, own);
            world.multiplyMatrices(mesh.matrixWorld, own);
            if (mesh.instanceColor) { mesh.getColorAt(i, tint); }
            var color = mesh.instanceColor ? tint : null;
            if (!this.drawBall(mesh.geometry, material, world, color)) {
                this.drawInstance(mesh.geometry, material, world, color);
            }
        }
    };

    /**
     * Draw a small sphere pixel by pixel instead of through its triangles, which are smaller than
     * a pixel by then. A plot of thousands of points is only quick enough this way.
     *
     * @returns whether it could be drawn like this
     */
    SoftwareRenderer.prototype.drawBall = function (geometry, material, world, tint) {
        if (geometry.type !== 'SphereGeometry' || material.transparent || material.clippingPlanes) {
            return false;
        }
        var THREE = global.THREE;
        var scale = new THREE.Vector3().setFromMatrixScale(world);
        if (Math.abs(scale.x - scale.y) + Math.abs(scale.x - scale.z) > 1e-6 * scale.x) { return false; }
        var radius = geometry.parameters.radius * scale.x;
        var at = new THREE.Vector3().setFromMatrixPosition(world)
            .applyMatrix4(this.camera.matrixWorldInverse);
        var color = this.surfaceColor(material, tint);
        var v = [at.x, at.y, at.z, 0, 0, 1, color[0], color[1], color[2]];
        if (clipVertices([v], this.clipPlanes(material), true).length === 0) { return true; }
        var middle = this.project(v, 0);
        var size = Math.abs(this.project([at.x, at.y + radius, at.z, 0, 0, 0, 0, 0, 0], 0)[1] - middle[1]);
        if (size > 12 * this.quality) { return false; }
        size = Math.max(size, 0.5);
        var front = this.project([at.x, at.y, at.z + radius, 0, 0, 0, 0, 0, 0], 0)[2];
        var y1 = Math.min(this.h - 1, Math.floor(middle[1] + size));
        var x1 = Math.min(this.w - 1, Math.floor(middle[0] + size));
        for (var y = Math.max(0, Math.floor(middle[1] - size)); y <= y1; y++) {
            for (var x = Math.max(0, Math.floor(middle[0] - size)); x <= x1; x++) {
                var nx = (x + 0.5 - middle[0]) / size, ny = (middle[1] - y - 0.5) / size;
                var rest = 1 - nx * nx - ny * ny;
                if (rest < 0) { continue; }
                var nz = Math.sqrt(rest);
                var depth = middle[2] + (front - middle[2]) * nz;
                if (depth > this.depth[y * this.w + x]) { continue; }
                var lit = [at.x + nx * radius, at.y + ny * radius, at.z + nz * radius,
                    nx, ny, nz, color[0], color[1], color[2]];
                this.light(lit, 0, material);
                this.plot(y * this.w + x, depth, lit[6], lit[7], lit[8], material);
            }
        }
        return true;
    };

    SoftwareRenderer.prototype.surfaceColor = function (material, tint) {
        var c = material.color;
        return tint ? [c.r * tint.r, c.g * tint.g, c.b * tint.b] : [c.r, c.g, c.b];
    };

    SoftwareRenderer.prototype.drawInstance = function (geometry, material, world, tint) {
        var THREE = global.THREE;
        var positions = geometry.getAttribute('position');
        if (!positions || positions.count === 0) { return; }
        var normals = geometry.getAttribute('normal');
        var colors = material.vertexColors ? geometry.getAttribute('color') : null;
        var lit = material.isMeshPhongMaterial && !!normals;
        var modelView = new THREE.Matrix4().multiplyMatrices(this.camera.matrixWorldInverse, world);
        var m = modelView.elements;
        var n = new THREE.Matrix3().getNormalMatrix(modelView).elements;
        var base = this.surfaceColor(material, tint);
        var count = positions.count;
        var vertices = new Array(count);
        for (var i = 0; i < count; i++) {
            var x = positions.getX(i), y = positions.getY(i), z = positions.getZ(i);
            var v = [m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13],
                m[2] * x + m[6] * y + m[10] * z + m[14], 0, 0, 0, base[0], base[1], base[2]];
            if (lit) {
                x = normals.getX(i); y = normals.getY(i); z = normals.getZ(i);
                v[3] = n[0] * x + n[3] * y + n[6] * z;
                v[4] = n[1] * x + n[4] * y + n[7] * z;
                v[5] = n[2] * x + n[5] * y + n[8] * z;
            }
            if (colors) {
                v[6] *= colors.getX(i); v[7] *= colors.getY(i); v[8] *= colors.getZ(i);
            }
            vertices[i] = v;
        }
        var planes = this.clipPlanes(material);
        var index = geometry.getIndex();
        var corners = index ? index.count : count;
        var mirrored = world.determinant() < 0;
        for (i = 0; i + 2 < corners; i += 3) {
            var a = vertices[index ? index.getX(i) : i];
            var b = vertices[index ? index.getX(i + 1) : i + 1];
            var c = vertices[index ? index.getX(i + 2) : i + 2];
            var polygon = clipVertices([a, b, c], planes, false);
            if (polygon.length < 3) { continue; }
            var screen = [];
            var area = 0;
            for (var j = 0; j < polygon.length; j++) { screen.push(this.project(polygon[j], 0)); }
            for (j = 1; j + 1 < screen.length; j++) {
                area += (screen[j][0] - screen[0][0]) * (screen[j + 1][1] - screen[0][1])
                    - (screen[j + 1][0] - screen[0][0]) * (screen[j][1] - screen[0][1]);
            }
            // y points down on the screen, so a front face, counterclockwise, has a negative area
            var front = area < 0 !== mirrored;
            if (area === 0 || (material.side === THREE.FrontSide && !front)
                || (material.side === THREE.BackSide && front)) {
                continue;
            }
            for (j = 1; j + 1 < polygon.length; j++) {
                this.litTriangle(polygon[0], polygon[j], polygon[j + 1], material, lit, !front, 0);
            }
        }
    };

    /**
     * Light a triangle at its corners and draw it. A large one is halved along its longest edge
     * first, or the light would be spread evenly over a big face that has a highlight in it.
     */
    SoftwareRenderer.prototype.litTriangle = function (a, b, c, material, lit, flipped, level) {
        // a thick line drawn on a surface comes nearer too; the material asks for it this way
        var bias = material.polygonOffset && material.polygonOffsetFactor < 0 ? LINE_BIAS : 0;
        var pa = this.project(a, bias), pb = this.project(b, bias), pc = this.project(c, bias);
        if (lit && level < 12) {
            var limit = MAX_LIT_EDGE * this.quality;
            var ab = Math.pow(pa[0] - pb[0], 2) + Math.pow(pa[1] - pb[1], 2);
            var bc = Math.pow(pb[0] - pc[0], 2) + Math.pow(pb[1] - pc[1], 2);
            var ca = Math.pow(pc[0] - pa[0], 2) + Math.pow(pc[1] - pa[1], 2);
            if (Math.max(ab, bc, ca) > limit * limit) {
                if (bc >= ab && bc >= ca) {
                    var t = a; a = b; b = c; c = t;
                } else if (ca >= ab) {
                    t = a; a = c; c = b; b = t;
                }
                // a and b now span the longest edge
                var middle = mix(a, b, 0.5);
                this.litTriangle(a, middle, c, material, lit, flipped, level + 1);
                this.litTriangle(middle, b, c, material, lit, flipped, level + 1);
                return;
            }
        }
        if (lit) {
            pa = this.shaded(a, pa, material, flipped);
            pb = this.shaded(b, pb, material, flipped);
            pc = this.shaded(c, pc, material, flipped);
        }
        if (material.transparent && material.opacity < 1) {
            this.translucent.push({ a: pa, b: pb, c: pc, material: material,
                z: a[2] + b[2] + c[2] });
        } else {
            this.fillTriangle(pa, pb, pc, material);
        }
    };

    SoftwareRenderer.prototype.shaded = function (v, screen, material, flipped) {
        var lit = v.slice();
        if (flipped) { lit[3] = -lit[3]; lit[4] = -lit[4]; lit[5] = -lit[5]; }
        this.light(lit, 0, material);
        screen[3] = lit[6]; screen[4] = lit[7]; screen[5] = lit[8];
        return screen;
    };

    /** Colour one pixel, over what is there if the material can be seen through. */
    SoftwareRenderer.prototype.plot = function (at, depth, r, g, b, material) {
        var table = srgbTable();
        var bytes = this.bytes;
        var o = at * 4;
        r = table[r <= 0 ? 0 : r >= 1 ? 4095 : (r * 4095 + 0.5) | 0];
        g = table[g <= 0 ? 0 : g >= 1 ? 4095 : (g * 4095 + 0.5) | 0];
        b = table[b <= 0 ? 0 : b >= 1 ? 4095 : (b * 4095 + 0.5) | 0];
        if (material.transparent && material.opacity < 1) {
            var alpha = material.opacity;
            bytes[o] += (r - bytes[o]) * alpha;
            bytes[o + 1] += (g - bytes[o + 1]) * alpha;
            bytes[o + 2] += (b - bytes[o + 2]) * alpha;
        } else {
            bytes[o] = r;
            bytes[o + 1] = g;
            bytes[o + 2] = b;
        }
        if (material.depthWrite) { this.depth[at] = depth; }
    };

    SoftwareRenderer.prototype.fillTriangle = function (a, b, c, material) {
        var w = this.w, depths = this.depth;
        var area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
        if (area < 0) {
            var t = b; b = c; c = t;
            area = -area;
        }
        if (!(area > 1e-9)) { return; }
        var x0 = Math.max(0, Math.ceil(Math.min(a[0], b[0], c[0]) - 0.5));
        var x1 = Math.min(w - 1, Math.floor(Math.max(a[0], b[0], c[0]) - 0.5));
        var y0 = Math.max(0, Math.ceil(Math.min(a[1], b[1], c[1]) - 0.5));
        var y1 = Math.min(this.h - 1, Math.floor(Math.max(a[1], b[1], c[1]) - 0.5));
        // the share of b and of c in a pixel, and how both change along a row and down a column
        var bx = (c[1] - a[1]) / area, by = (a[0] - c[0]) / area;
        var cx = (a[1] - b[1]) / area, cy = (b[0] - a[0]) / area;
        for (var y = y0; y <= y1; y++) {
            var sb = (x0 + 0.5 - a[0]) * bx + (y + 0.5 - a[1]) * by;
            var sc = (x0 + 0.5 - a[0]) * cx + (y + 0.5 - a[1]) * cy;
            var at = y * w + x0;
            for (var x = x0; x <= x1; x++, at++, sb += bx, sc += cx) {
                // the small allowance closes the seam two rounded neighbours would leave
                if (sb < -1e-7 || sc < -1e-7 || sb + sc > 1.0000001) { continue; }
                var depth = a[2] + sb * (b[2] - a[2]) + sc * (c[2] - a[2]);
                if (depth > depths[at]) { continue; }
                this.plot(at, depth, a[3] + sb * (b[3] - a[3]) + sc * (c[3] - a[3]),
                    a[4] + sb * (b[4] - a[4]) + sc * (c[4] - a[4]),
                    a[5] + sb * (b[5] - a[5]) + sc * (c[5] - a[5]), material);
            }
        }
    };

    SoftwareRenderer.prototype.drawLine = function (line) {
        var THREE = global.THREE;
        var material = line.material;
        if (!material.visible || (material.transparent && material.opacity <= 0)) { return; }
        var positions = line.geometry.getAttribute('position');
        var colors = material.vertexColors ? line.geometry.getAttribute('color') : null;
        var along = material.isLineDashedMaterial ? line.geometry.getAttribute('lineDistance') : null;
        var m = new THREE.Matrix4()
            .multiplyMatrices(this.camera.matrixWorldInverse, line.matrixWorld).elements;
        var c = material.color;
        var planes = this.clipPlanes(material);
        var previous = null;
        for (var i = 0; i < positions.count; i++) {
            var x = positions.getX(i), y = positions.getY(i), z = positions.getZ(i);
            var v = [m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13],
                m[2] * x + m[6] * y + m[10] * z + m[14], 0, 0, 0,
                c.r * (colors ? colors.getX(i) : 1), c.g * (colors ? colors.getY(i) : 1),
                c.b * (colors ? colors.getZ(i) : 1), along ? along.getX(i) : 0];
            if (previous && (!line.isLineSegments || i % 2 === 1)) {
                var ends = clipVertices([previous, v], planes, true);
                if (ends.length === 2) {
                    var a = this.project(ends[0], LINE_BIAS), b = this.project(ends[1], LINE_BIAS);
                    // where the ends lie along a dashed line
                    a.push(ends[0][STRIDE]);
                    b.push(ends[1][STRIDE]);
                    if (material.transparent && material.opacity < 1) {
                        this.translucent.push({ a: a, b: b, c: null, material: material,
                            z: (ends[0][2] + ends[1][2]) * 1.5 });
                    } else {
                        this.strokeSegment(a, b, material);
                    }
                }
            }
            previous = v;
        }
    };

    SoftwareRenderer.prototype.strokeSegment = function (a, b, material) {
        var w = this.w, h = this.h, width = this.lineWidth;
        var dx = b[0] - a[0], dy = b[1] - a[1];
        var steep = Math.abs(dy) > Math.abs(dx);
        var major = steep ? 1 : 0, minor = 1 - major;
        if (a[major] > b[major]) {
            var t = a; a = b; b = t;
            dx = -dx;
            dy = -dy;
        }
        var length = steep ? dy : dx;
        var from = Math.max(0, Math.floor(a[major]));
        var to = Math.min((steep ? h : w) - 1, Math.floor(b[major]));
        var dashed = material.isLineDashedMaterial;
        var period = dashed ? material.dashSize + material.gapSize : 0;
        var limit = steep ? w : h;
        for (var i = from; i <= to; i++) {
            var s = length > 0 ? Math.max(0, Math.min(1, (i + 0.5 - a[major]) / length)) : 0;
            if (dashed && (a[6] + s * (b[6] - a[6])) % period > material.dashSize) { continue; }
            var depth = a[2] + s * (b[2] - a[2]);
            var first = Math.round(a[minor] + s * (b[minor] - a[minor]) - width / 2);
            for (var k = first; k < first + width; k++) {
                if (k < 0 || k >= limit) { continue; }
                var at = steep ? i * w + k : k * w + i;
                if (depth > this.depth[at] + SAME_DEPTH) { continue; }
                this.plot(at, depth, a[3] + s * (b[3] - a[3]), a[4] + s * (b[4] - a[4]),
                    a[5] + s * (b[5] - a[5]), material);
            }
        }
    };

    /**
     * Lay a label over the finished picture, without the parts that something nearer hides.
     *
     * <p>Which parts those are goes into a mask that is multiplied into the label, so the label
     * itself never has to be read back.
     */
    SoftwareRenderer.prototype.drawSprite = function (ctx, sprite) {
        var THREE = global.THREE;
        var image = sprite.material.map && sprite.material.map.image;
        if (!image) { return; }
        var at = new THREE.Vector3().setFromMatrixPosition(sprite.matrixWorld)
            .applyMatrix4(this.camera.matrixWorldInverse);
        var vertex = [at.x, at.y, at.z, 0, 0, 0, 0, 0, 0];
        if (clipVertices([vertex], this.clipPlanes(sprite.material), true).length === 0) { return; }
        var p = this.project(vertex, 0);
        // both are in pixels of the page, which is what updateSpriteScales aims at
        var width = sprite.userData.pixelWidth, height = sprite.userData.pixelHeight;
        var left = p[0] / this.quality - width / 2, top = p[1] / this.quality - height / 2;
        var ratio = this.pixelRatio;

        var q = this.quality;
        var x0 = Math.floor(left * q), y0 = Math.floor(top * q);
        var mw = Math.ceil(width * q) + 1, mh = Math.ceil(height * q) + 1;
        var mask = null, hidden = 0;
        if (sprite.material.depthTest) {
            mask = new Uint8ClampedArray(mw * mh * 4);
            for (var y = 0; y < mh; y++) {
                for (var x = 0; x < mw; x++) {
                    var bx = x0 + x, by = y0 + y;
                    if (bx >= 0 && by >= 0 && bx < this.w && by < this.h
                        && this.depth[by * this.w + bx] < p[2]) {
                        hidden++;
                    } else {
                        mask[(y * mw + x) * 4 + 3] = 255;
                    }
                }
            }
        }
        if (hidden === 0) {
            ctx.drawImage(image, left * ratio, top * ratio, width * ratio, height * ratio);
            return;
        }
        if (hidden === mw * mh) { return; }
        this.mask.width = mw;
        this.mask.height = mh;
        this.mask.getContext('2d').putImageData(new ImageData(mask, mw, mh), 0, 0);
        var scale = ratio / q;
        this.scratch.width = Math.ceil(mw * scale);
        this.scratch.height = Math.ceil(mh * scale);
        var pen = this.scratch.getContext('2d');
        pen.drawImage(image, (left - x0 / q) * ratio, (top - y0 / q) * ratio,
            width * ratio, height * ratio);
        pen.globalCompositeOperation = 'destination-in';
        pen.drawImage(this.mask, 0, 0, mw * scale, mh * scale);
        ctx.drawImage(this.scratch, x0 * scale, y0 * scale);
    };

    /** Whether the page has been told once that it has to do without WebGL. */
    var softwareAnnounced = false;

    /**
     * WebGL if the browser provides it, and the processor if it does not.
     *
     * <p>Asked again for every scene: a browser can lose WebGL, or get it back, while the page is
     * open.
     */
    function createRenderer() {
        try {
            return new global.THREE.WebGLRenderer({ antialias: true, alpha: true });
        } catch (error) {
            if (hasWebGL()) { throw error; }
            if (!softwareAnnounced) {
                softwareAnnounced = true;
                console.warn('symja_webgl: this browser did not provide WebGL (' + error
                    + '), so 3D graphics are drawn without it, which is slower. The cause is'
                    + ' usually hardware acceleration switched off, or a graphics driver the'
                    + ' browser declines to use.');
            }
            return new SoftwareRenderer();
        }
    }

    // ------------------------------------------------------------------ scene

    /**
     * Show a graphic in a container.
     *
     * <p>A browser allows only a handful of WebGL contexts at once - well under the number of
     * graphics a document of worked examples contains - and quietly discards the oldest when the
     * limit is passed, which leaves earlier graphics blank. So a scene is built when it comes near
     * the viewport and torn down again when it leaves, and a page may then hold any number.
     */
    /** How long to wait for the three.js module before saying it is not coming. */
    var WAIT_FOR_THREE_MILLIS = 10000;

    function renderSymjaWebGL(containerId, data) {
        if (!global.THREE) {
            // three.js is loaded as a module, which is deferred until the page has been parsed,
            // so a graphic in the page body can arrive first. Wait for the loader to drain us.
            global.SymjaWebGLQueue = global.SymjaWebGLQueue || [];
            global.SymjaWebGLQueue.push([containerId, data]);
            // ...but it may also never arrive. An ES module is refused outright if the server
            // gives it the wrong content type, where a classic script would have been accepted,
            // so this is the one failure that takes out 3D graphics and nothing else on the page.
            // Waiting quietly for it forever is what made that look like a graphic that simply
            // does not render.
            global.setTimeout(function () {
                if (!global.THREE) {
                    var box = document.getElementById(containerId);
                    if (box && !box.firstChild) {
                        showFailure(box, 'three.js did not load, so there is nothing to draw with.'
                            + ' The browser console says why it was refused.');
                    }
                }
            }, WAIT_FOR_THREE_MILLIS);
            return;
        }
        var container = document.getElementById(containerId);
        if (!container) {
            console.error('symja_webgl: container not found: ' + containerId);
            return;
        }
        if (typeof IntersectionObserver !== 'function') {
            buildScene(container, data);
            return;
        }
        var live = null;
        // whether this container has a picture in it, live or still. A scene that has never been
        // near the viewport has nothing to show, and an empty bordered box reads as a graphic that
        // failed rather than one that has not been drawn yet - which in a gallery, where the page
        // ends up showing the last cells, is what every 3D result above the fold looks like.
        var drawn = false;
        var observer = new IntersectionObserver(function (entries) {
            for (var i = 0; i < entries.length; i++) {
                if (entries[i].isIntersecting) {
                    if (!live) {
                        try {
                            live = buildScene(container, data);
                            drawn = true;
                        } catch (error) {
                            console.error('symja_webgl: ' + containerId + ': ' + error);
                            observer.disconnect();
                            showFailure(container, failureMessage(error));
                        }
                    }
                } else if (live) {
                    // dispose leaves the last frame behind as a still
                    live.dispose();
                    live = null;
                } else if (!drawn) {
                    // out of view and never drawn: render it once and hand the context straight
                    // back, which leaves the still without holding a context for a scene nobody
                    // is looking at. Scrolling to it builds the live scene over the still.
                    drawn = true;
                    try {
                        buildScene(container, data).dispose();
                    } catch (error) {
                        console.error('symja_webgl: ' + containerId + ': ' + error);
                        observer.disconnect();
                        showFailure(container, failureMessage(error));
                    }
                }
            }
        }, { rootMargin: '300px 0px' });
        observer.observe(container);
    }

    /**
     * Lay a Prolog or Epilog picture over the canvas.
     *
     * The converter has already drawn it, with the ordinary two dimensional renderer and at the
     * size of this view, so there is nothing to interpret here: it is placed over the same box the
     * canvas occupies. Clicks pass through it, so it never gets in the way of turning the scene.
     */
    function addFlatOverlay(container, svg, width, height) {
        if (!svg) { return; }
        var layer = document.createElement('div');
        layer.style.cssText = 'position:absolute;left:0;top:0;pointer-events:none;'
            + 'width:' + width + 'px;height:' + height + 'px;';
        layer.innerHTML = svg;
        var picture = layer.firstElementChild;
        if (picture) {
            // The overlay is drawn in scaled coordinates, so it belongs to the whole view however
            // large that turns out to be. Left at the size it was drawn at it would sit in a
            // corner of a bigger canvas, which is where the label ended up.
            picture.removeAttribute('style');
            picture.setAttribute('width', '100%');
            picture.setAttribute('height', '100%');
            picture.setAttribute('preserveAspectRatio', 'none');
        }
        container.appendChild(layer);
    }

    /** Four insets from the scene as left, right, bottom, top, or zero on every side. */
    function insets(spec) {
        if (spec && spec.length >= 4) { return spec; }
        return [0, 0, 0, 0];
    }

    /** The six sides of the scene's box, as half spaces that keep what is inside it. */
    function boxPlanes(visualMin, visualMax) {
        var THREE = global.THREE;
        return [
            new THREE.Plane(new THREE.Vector3(1, 0, 0), -visualMin.x),
            new THREE.Plane(new THREE.Vector3(-1, 0, 0), visualMax.x),
            new THREE.Plane(new THREE.Vector3(0, 1, 0), -visualMin.y),
            new THREE.Plane(new THREE.Vector3(0, -1, 0), visualMax.y),
            new THREE.Plane(new THREE.Vector3(0, 0, 1), -visualMin.z),
            new THREE.Plane(new THREE.Vector3(0, 0, -1), visualMax.z)
        ];
    }

    /**
     * Draw the clipping planes themselves, which is what ClipPlanesStyle asks for.
     *
     * Each plane is a square big enough to cross the scene, laid in the plane and cut down by
     * the others, so what shows is the piece that fills the cut it made. Without a style nothing
     * is drawn, which is what the option defaults to.
     */
    function addClipPlaneSurfaces(parent, data, clipPlanes, scaleVector, visualMin, visualMax) {
        var THREE = global.THREE;
        if (!data.clipPlanesStyle) { return; }
        var size = new THREE.Vector3().subVectors(visualMax, visualMin);
        var reach = size.length();
        var centre = new THREE.Vector3().addVectors(visualMin, visualMax).multiplyScalar(0.5);
        for (var i = 0; i < clipPlanes.length && i < data.clipPlanesStyle.length; i++) {
            var style = data.clipPlanesStyle[i];
            var material = new THREE.MeshBasicMaterial({
                color: style.color,
                transparent: style.opacity < 1.0,
                opacity: typeof style.opacity === 'number' ? style.opacity : 1.0,
                side: THREE.DoubleSide,
                // cut by the other planes, but never by its own, and kept inside the box so it
                // fills the cut it made rather than sweeping across the whole view
                clippingPlanes: clipPlanes.filter(function (p, j) { return j !== i; })
                    .concat(boxPlanes(visualMin, visualMax))
            });
            var quad = new THREE.Mesh(new THREE.PlaneGeometry(reach, reach), material);
            var plane = clipPlanes[i];
            // face along the plane's normal, and sit where it passes closest to the scene
            quad.quaternion.setFromUnitVectors(new THREE.Vector3(0, 0, 1), plane.normal);
            quad.position.copy(plane.projectPoint(centre, new THREE.Vector3()));
            // the geometry is added to the scaled group, so undo that scaling for this square
            quad.scale.set(1 / scaleVector.x, 1 / scaleVector.y, 1 / scaleVector.z);
            parent.add(quad);
        }
    }

    function buildScene(container, data) {
        var THREE = global.THREE;
        var width = container.clientWidth || 360;
        var height = container.clientHeight || 360;

        // ImageMargins is room kept outside the picture, so it is left around the whole box;
        // ImagePadding is room kept inside it and PlotRegion narrows the drawing further. All
        // three are worked out the same way here as they are for the static picture, so the two
        // outputs frame the scene alike.
        var margins = insets(data.imageMargins);
        var padding = insets(data.imagePadding);
        if (data.imageMargins) {
            container.style.margin = margins[3] + 'px ' + margins[1] + 'px '
                + margins[2] + 'px ' + margins[0] + 'px';
        }
        var areaLeft = padding[0];
        var areaBottom = padding[2];
        var areaWidth = Math.max(1, width - padding[0] - padding[1]);
        var areaHeight = Math.max(1, height - padding[2] - padding[3]);
        if (data.plotRegion && data.plotRegion.length >= 2) {
            var rx = data.plotRegion[0];
            var ry = data.plotRegion[1];
            areaLeft += rx[0] * areaWidth;
            areaBottom += ry[0] * areaHeight;
            areaWidth = Math.max(1, (rx[1] - rx[0]) * areaWidth);
            areaHeight = Math.max(1, (ry[1] - ry[0]) * areaHeight);
        }
        var inset = areaWidth !== width || areaHeight !== height;
        if (inset && !container.style.position) { container.style.position = 'relative'; }
        width = areaWidth;
        height = areaHeight;

        var scene = new THREE.Scene();
        if (typeof data.background === 'number') {
            scene.background = new THREE.Color(data.background);
        } else {
            scene.background = new THREE.Color(0xffffff);
        }

        var renderer = createRenderer();
        renderer.setPixelRatio(Math.min(global.devicePixelRatio || 1, 2));
        renderer.setSize(width, height);
        while (container.firstChild) { container.removeChild(container.firstChild); }
        // the overlays are positioned against the container, so it has to be a positioned box
        if (!container.style.position) { container.style.position = 'relative'; }
        addFlatOverlay(container, data.prolog, width, height);
        if (inset) {
            renderer.domElement.style.position = 'absolute';
            renderer.domElement.style.left = areaLeft + 'px';
            // the drawing area is measured from the bottom, the page from the top
            renderer.domElement.style.bottom = areaBottom + 'px';
        }
        container.appendChild(renderer.domElement);
        addFlatOverlay(container, data.epilog, width, height);

        // --- the data range, and the box the scene is drawn in

        var ranges = data.plotRange || [[-1, 1], [-1, 1], [-1, 1]];
        var dataMin = new THREE.Vector3(ranges[0][0], ranges[1][0], ranges[2][0]);
        var dataMax = new THREE.Vector3(ranges[0][1], ranges[1][1], ranges[2][1]);
        var dataSize = dataMax.clone().sub(dataMin);

        // BoxRatios reshapes the box the data is drawn into; without it the data keeps its own
        // proportions, which is what Automatic means
        var ratios = data.boxRatios;
        var scaleVector = new THREE.Vector3(1, 1, 1);
        if (ratios && ratios.length === 3) {
            var longest = Math.max(dataSize.x, Math.max(dataSize.y, dataSize.z)) || 1;
            var maxRatio = Math.max(ratios[0], Math.max(ratios[1], ratios[2])) || 1;
            scaleVector.set(
                dataSize.x > 1e-12 ? (ratios[0] / maxRatio) * longest / dataSize.x : 1,
                dataSize.y > 1e-12 ? (ratios[1] / maxRatio) * longest / dataSize.y : 1,
                dataSize.z > 1e-12 ? (ratios[2] / maxRatio) * longest / dataSize.z : 1);
        }

        // ClipPlanes cuts the contents down to a half space each. The planes are given in the
        // data's own coordinates and the contents are drawn in a box that has been squared up, so
        // the normals follow the same scaling: scaling a point by s turns n.p + d into
        // (n/s).p' + d. They are applied to the contents alone, not through the renderer, so the
        // box and the axes around the scene stay whole.
        // The sides of an explicit PlotRange cut the solids which stick out in the same way. They come
        // last, as ClipPlanesStyle counts the ClipPlanes.
        var clipPlanes = [];
        var halfSpaces = (data.clipPlanes || []).concat(data.rangePlanes || []);
        if (halfSpaces.length > 0) {
            for (var ci = 0; ci < halfSpaces.length; ci++) {
                var spec = halfSpaces[ci];
                if (!spec || spec.length < 4) { continue; }
                var normal = new THREE.Vector3(spec[0] / scaleVector.x, spec[1] / scaleVector.y,
                    spec[2] / scaleVector.z);
                var length = normal.length();
                if (length < 1e-12) { continue; }
                clipPlanes.push(new THREE.Plane(normal.divideScalar(length), spec[3] / length));
            }
        }
        if (clipPlanes.length > 0) { renderer.localClippingEnabled = true; }

        var objects = new THREE.Group();
        objects.scale.copy(scaleVector);
        // markers keep their own shape whatever proportions the box is given, so they live
        // outside the scaled group and carry their positions across themselves
        var markers = new THREE.Group();

        var visualMin = dataMin.clone().multiply(scaleVector);
        var visualMax = dataMax.clone().multiply(scaleVector);
        var visualBox = new THREE.Box3(visualMin.clone().min(visualMax),
            visualMin.clone().max(visualMax));
        var center = visualBox.getCenter(new THREE.Vector3());
        var visualSize = visualBox.getSize(new THREE.Vector3());
        var maxDim = Math.max(visualSize.x, Math.max(visualSize.y, visualSize.z)) || 1;
        // sizes the converter wrote as fractions are fractions of this
        var diagonal = typeof data.diagonal === 'number' && data.diagonal > 0
            ? data.diagonal : visualSize.length() || 1;
        // a marker sits in the unscaled frame, so its size is measured against the box as drawn
        var visualDiagonal = visualSize.length() || diagonal;

        // --- geometry

        if (data.elements) {
            for (var i = 0; i < data.elements.length; i++) {
                var el = data.elements[i];
                if (data.plainLights && !el.lights) {
                    // the surface is lit by the lights of the scene as by lights of its own,
                    // `SVGGraphics3D.lightPlainly` does the same
                    el.lights = data.lights;
                    if (typeof el.specularity !== 'number') { el.specularity = 0; }
                }
                var built = null;
                var group = new THREE.Group();
                switch (el.type) {
                    case 'Polygon': built = buildPolygon(el); break;
                    case 'Sphere': buildSpheres(el, diagonal, group); built = group; break;
                    case 'Cylinder': built = buildCylinder(el); break;
                    case 'Cone': built = buildCone(el); break;
                    case 'Cuboid': built = buildCuboid(el); break;
                    case 'Polyhedron': built = buildPolyhedron(el); break;
                    case 'Tube': built = buildTube(el); break;
                    case 'Line': buildPolylines(el, diagonal, group); built = group; break;
                    case 'Arrow': buildArrow(el, diagonal, group); built = group; break;
                    case 'Point':
                        // the instanced mesh goes straight into markers, so it is labelled there
                        buildPoints(el, visualDiagonal, markers, scaleVector, el.tooltip);
                        built = null;
                        break;
                    case 'BSplineCurve':
                        buildCurve(el, diagonal, group, makeBSplineCurve(el));
                        built = group;
                        break;
                    case 'BezierCurve': buildBezier(el, diagonal, group); built = group; break;
                    case 'Text': built = null; break;
                    default: built = null; break;
                }
                if (el.type === 'Text') {
                    var textSprite = makeTextSprite(el.text, {
                        fontSize: el.fontSize, fontFamily: el.fontFamily,
                        fontWeight: el.fontWeight, fontStyle: el.fontStyle,
                        color: cssColor(el.color, '#000000')
                    });
                    textSprite.position.set(el.position[0], el.position[1], el.position[2]);
                    if (el.matrix && el.matrix.length === 16) {
                        textSprite.position.applyMatrix4(new THREE.Matrix4().fromArray(el.matrix));
                    }
                    textSprite.position.multiply(scaleVector);
                    textSprite.userData.constantSize = true;
                    tagTooltip(textSprite, el.tooltip);
                    markers.add(textSprite);
                    continue;
                }
                if (!built) { continue; }
                if (el.matrix && el.matrix.length === 16) {
                    built.applyMatrix4(new THREE.Matrix4().fromArray(el.matrix));
                }
                tagTooltip(built, el.tooltip);
                objects.add(built);
            }
        }
        if (clipPlanes.length > 0) {
            // the contents are cut; the box and the axes are added elsewhere and stay whole
            objects.traverse(function (node) {
                if (node.material) {
                    var materials = Array.isArray(node.material) ? node.material : [node.material];
                    for (var mi = 0; mi < materials.length; mi++) {
                        materials[mi].clippingPlanes = clipPlanes;
                        materials[mi].clipShadows = true;
                        if (materials[mi].userData.closedSolid && !materials[mi].transparent) {
                            // where a solid is cut open its inside can be seen
                            materials[mi].side = THREE.DoubleSide;
                        }
                    }
                }
            });
            addClipPlaneSurfaces(objects, data, clipPlanes, scaleVector, visualMin, visualMax);
        }

        scene.add(objects);
        scene.add(markers);

        // --- camera

        var viewPoint = data.viewPoint || [1.3, -2.4, 2.0];
        var viewVertical = data.viewVertical || [0, 0, 1];
        var orthographic = data.viewProjection === 'Orthographic';
        var fov = typeof data.viewAngle === 'number' ? data.viewAngle : 35;

        // ViewPoint is given in a box whose longest side is 1, so the distance scales with maxDim
        var direction = new THREE.Vector3(viewPoint[0], viewPoint[1], viewPoint[2]);
        if (direction.lengthSq() === 0) { direction.set(1.3, -2.4, 2.0); }
        var distance = direction.length() * maxDim;
        var target = data.viewCenter
            ? new THREE.Vector3(data.viewCenter[0], data.viewCenter[1], data.viewCenter[2])
                .multiply(scaleVector)
            : center;

        // SphericalRegion fits the sphere around the scene rather than the scene itself, so the
        // picture keeps its size however the scene is turned
        var spherical = data.sphericalRegion === true;
        var radius = visualSize.length() / 2;

        var camera;
        if (orthographic) {
            var half = (spherical ? radius : visualSize.length() * 0.6) * 1.05;
            var aspect = width / height;
            camera = new THREE.OrthographicCamera(-half * aspect, half * aspect, half, -half,
                0.01, distance * 100);
        } else {
            camera = new THREE.PerspectiveCamera(fov, width / height, maxDim * 0.01, maxDim * 100);
            // widen the distance if the box would not fit in the field of view
            var fitDistance = spherical
                ? radius / Math.sin(fov * Math.PI / 360)
                : visualSize.length() / (2 * Math.tan(fov * Math.PI / 360));
            distance = Math.max(distance, fitDistance * 1.05);
        }
        // ViewRange keeps only what lies between two distances from the camera
        if (data.viewRange && data.viewRange.length >= 2) {
            camera.near = Math.max(1e-6, data.viewRange[0]);
            camera.far = data.viewRange[1];
            camera.updateProjectionMatrix();
        }
        camera.up.set(viewVertical[0], viewVertical[1], viewVertical[2]);
        camera.position.copy(target).add(direction.clone().normalize().multiplyScalar(distance));
        camera.lookAt(target);
        scene.add(camera);

        // ViewMatrix says outright what the other view options describe. Symja writes its
        // matrices a row at a time, which is the order Matrix4.set takes them in.
        var fixedCamera = false;
        if (data.viewTransform && data.viewTransform.length === 16) {
            var t = data.viewTransform;
            var view = new THREE.Matrix4().set(t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7],
                t[8], t[9], t[10], t[11], t[12], t[13], t[14], t[15]);
            camera.matrixAutoUpdate = false;
            camera.matrixWorldInverse.copy(view);
            camera.matrixWorld.copy(view).invert();
            camera.matrix.copy(camera.matrixWorld);
            var p = data.viewProjectionMatrix;
            if (p && p.length === 16) {
                camera.projectionMatrix.set(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7],
                    p[8], p[9], p[10], p[11], p[12], p[13], p[14], p[15]);
                camera.projectionMatrixInverse.copy(camera.projectionMatrix).invert();
            }
            fixedCamera = true;
        }

        var controls = new THREE.OrbitControls(camera, renderer.domElement);
        controls.enableDamping = true;
        controls.dampingFactor = 0.12;
        controls.target.copy(target);
        if (fixedCamera) {
            // turning the scene would undo the matrices the call gave
            controls.enabled = false;
        } else {
            controls.update();
        }

        // --- lights

        if (data.lights) {
            for (var li = 0; li < data.lights.length; li++) {
                var spec = data.lights[li];
                var light = null;
                var intensity = (typeof spec.intensity === 'number' ? spec.intensity : 1)
                    * LIGHT_INTENSITY;
                // The colour is passed as written, so three.js reads it the same way it reads a
                // surface colour. Taking the value as a linear coefficient instead washes the
                // shading out: the face that should be a deep magenta comes back pale lavender.
                var colour = spec.color;
                if (spec.type === 'AmbientLight') {
                    light = new THREE.AmbientLight(colour, intensity);
                } else if (spec.type === 'DirectionalLight') {
                    light = new THREE.DirectionalLight(colour, intensity);
                    if (spec.position) {
                        light.position.set(spec.position[0], spec.position[1], spec.position[2]);
                    }
                } else if (spec.type === 'PointLight') {
                    light = new THREE.PointLight(colour, intensity, spec.distance || 0,
                        spec.decay || 1);
                    if (spec.position) {
                        light.position.set(spec.position[0], spec.position[1], spec.position[2])
                            .multiply(scaleVector);
                    }
                } else if (spec.type === 'SpotLight') {
                    light = new THREE.SpotLight(colour, intensity, spec.distance || 0,
                        spec.angle || Math.PI / 4, 0.2, spec.decay || 1);
                    if (spec.position) {
                        light.position.set(spec.position[0], spec.position[1], spec.position[2])
                            .multiply(scaleVector);
                    }
                    if (spec.target) {
                        var targetObject = new THREE.Object3D();
                        targetObject.position.set(spec.target[0], spec.target[1], spec.target[2])
                            .multiply(scaleVector);
                        scene.add(targetObject);
                        light.target = targetObject;
                    }
                }
                if (!light) { continue; }
                if (spec.fixedToCamera) {
                    // the light travels with the camera so a surface keeps its shading while it is
                    // being rotated, which is what the automatic lighting does
                    camera.add(light);
                    if (light.isDirectionalLight) {
                        // a directional light points from its position at its target, and the
                        // default target sits at the world origin; aiming it at the camera instead
                        // keeps the direction fixed in camera space as the camera moves
                        light.target = camera;
                    }
                } else {
                    scene.add(light);
                }
            }
        }

        // --- box, axes, ticks

        var decoration = new THREE.Group();
        scene.add(decoration);
        var sprites = [];

        var axesColor = typeof data.axesColor === 'number' ? data.axesColor : 0x000000;
        var boxColor = typeof data.boxColor === 'number' ? data.boxColor : 0xa0a0a0;
        var labelColor = cssColor(data.labelColor, '#000000');
        var tickColorCss = cssColor(typeof data.ticksColor === 'number' ? data.ticksColor
            : data.labelColor, '#000000');
        var labelFontSize = typeof data.labelFontSize === 'number' ? data.labelFontSize : 12;
        var labelFontFamily = data.labelFontFamily || 'Arial, sans-serif';

        if (data.boxed) {
            var boxGeometry = new THREE.BoxGeometry(visualSize.x || 1e-6, visualSize.y || 1e-6,
                visualSize.z || 1e-6);
            var edges = new THREE.EdgesGeometry(boxGeometry);
            var boxLines = new THREE.LineSegments(edges,
                new THREE.LineBasicMaterial({ color: boxColor }));
            boxLines.position.copy(center);
            decoration.add(boxLines);
        }

        if (data.faceGrids) {
            addFaceGrids(decoration, visualBox, data, ranges, scaleVector);
        }

        var axesGroup = new THREE.Group();
        decoration.add(axesGroup);

        /** The corners of the visual box, indexed by the sign pattern of each coordinate. */
        function corner(sx, sy, sz) {
            return new THREE.Vector3(sx > 0 ? visualMax.x : visualMin.x,
                sy > 0 ? visualMax.y : visualMin.y, sz > 0 ? visualMax.z : visualMin.z);
        }

        /**
         * Choose which of the four parallel box edges an axis is drawn on. Symja re-chooses as
         * the scene turns so the axis stays on the silhouette and never runs through the middle of
         * the object; x and y take the edge that sits lowest on screen, z the leftmost one.
         */
        function chooseEdge(axis) {
            var explicit = data.axesEdge && data.axesEdge[axis];
            var candidates = [];
            var signs = [[-1, -1], [-1, 1], [1, -1], [1, 1]];
            for (var c = 0; c < signs.length; c++) {
                var s = signs[c];
                if (Array.isArray(explicit) && (explicit[0] !== s[0] || explicit[1] !== s[1])) {
                    continue;
                }
                var start, end;
                if (axis === 0) {
                    start = corner(-1, s[0], s[1]); end = corner(1, s[0], s[1]);
                } else if (axis === 1) {
                    start = corner(s[0], -1, s[1]); end = corner(s[0], 1, s[1]);
                } else {
                    start = corner(s[0], s[1], -1); end = corner(s[0], s[1], 1);
                }
                candidates.push({ start: start, end: end });
            }
            if (candidates.length === 0) { return null; }
            if (candidates.length === 1) { return candidates[0]; }

            var best = null, bestScore = -Infinity;
            for (var k = 0; k < candidates.length; k++) {
                var mid = candidates[k].start.clone().add(candidates[k].end).multiplyScalar(0.5);
                var projected = mid.clone().project(camera);
                var score = axis === 2 ? -projected.x : -projected.y;
                if (score > bestScore) { bestScore = score; best = candidates[k]; }
            }
            return best;
        }

        function buildAxes() {
            while (axesGroup.children.length > 0) {
                var child = axesGroup.children.pop();
                if (child.material && child.material.map) { child.material.map.dispose(); }
                if (child.material) { child.material.dispose(); }
                if (child.geometry) { child.geometry.dispose(); }
            }
            sprites = sprites.filter(function (s) { return s.userData.constantSize; });

            var tickLength = maxDim * 0.02;
            for (var axis = 0; axis < 3; axis++) {
                if (!data.axes || !data.axes[axis]) { continue; }
                if (data.axesEdge && data.axesEdge[axis] === 'None') { continue; }
                var edge = chooseEdge(axis);
                if (!edge) { continue; }

                axesGroup.add(new THREE.Line(
                    new THREE.BufferGeometry().setFromPoints([edge.start, edge.end]),
                    new THREE.LineBasicMaterial({ color: axesColor })));

                // ticks point away from the box, so they never cut into the surface
                var mid = edge.start.clone().add(edge.end).multiplyScalar(0.5);
                var outward = mid.clone().sub(center);
                outward.setComponent(axis, 0);
                if (outward.lengthSq() < 1e-12) {
                    outward.set(axis === 2 ? -1 : 0, 0, axis === 2 ? 0 : -1);
                }
                outward.normalize();

                var ticks = (data.ticks && data.ticks[axis]) || [];
                var lo = ranges[axis][0];
                var span = ranges[axis][1] - ranges[axis][0];
                for (var t = 0; t < ticks.length; t++) {
                    var fraction = span > 0 ? (ticks[t].position - lo) / span : 0.5;
                    var point = edge.start.clone().lerp(edge.end, fraction);
                    var tip = point.clone().add(outward.clone().multiplyScalar(tickLength));
                    axesGroup.add(new THREE.Line(
                        new THREE.BufferGeometry().setFromPoints([point, tip]),
                        new THREE.LineBasicMaterial({ color: axesColor })));

                    var label = makeTextSprite(ticks[t].label, {
                        fontSize: labelFontSize, fontFamily: labelFontFamily,
                        color: tickColorCss
                    });
                    label.position.copy(point.clone()
                        .add(outward.clone().multiplyScalar(tickLength * 2.6)));
                    label.userData.constantSize = true;
                    axesGroup.add(label);
                    sprites.push(label);
                }

                var axisLabel = data.axesLabel && data.axesLabel[axis];
                if (axisLabel) {
                    var sprite = makeTextSprite(axisLabel, {
                        fontSize: labelFontSize * 1.15, fontFamily: labelFontFamily,
                        fontWeight: 'bold', color: labelColor
                    });
                    sprite.position.copy(mid.clone()
                        .add(outward.clone().multiplyScalar(tickLength * 6)));
                    sprite.userData.constantSize = true;
                    axesGroup.add(sprite);
                    sprites.push(sprite);
                }
            }
            updateSpriteScales(sprites, height, camera);
        }

        buildAxes();

        // constant-size text primitives need scaling too
        markers.traverse(function (child) {
            if (child.userData && child.userData.constantSize) { sprites.push(child); }
        });
        updateSpriteScales(sprites, height, camera);

        if (data.plotLabel) {
            addOverlay(container, data.plotLabel, labelColor, labelFontSize * 1.2);
        }
        if (data.showLegend && data.legendText) {
            addLegend(container, data.legendText);
        }

        // --- loop

        var lastCameraKey = '';
        var frame = 0;
        var disposed = false;
        function currentCameraKey() {
            return camera.position.x.toFixed(3) + ',' + camera.position.y.toFixed(3) + ','
                + camera.position.z.toFixed(3);
        }

        function animate() {
            if (disposed) { return; }
            frame = requestAnimationFrame(animate);
            controls.update();
            var key = currentCameraKey();
            if (key !== lastCameraKey) {
                lastCameraKey = key;
                // the chosen box edges depend on where the camera is
                buildAxes();
            }
            renderer.render(scene, camera);
        }
        animate();

        function resize() {
            var w = container.clientWidth, h = container.clientHeight;
            if (!w || !h) { return; }
            width = w;
            height = h;
            if (camera.isOrthographicCamera) {
                var half = visualSize.length() * 0.6;
                var aspect = w / h;
                camera.left = -half * aspect;
                camera.right = half * aspect;
                camera.top = half;
                camera.bottom = -half;
            } else {
                camera.aspect = w / h;
            }
            camera.updateProjectionMatrix();
            renderer.setSize(w, h);
            updateSpriteScales(sprites, h, camera);
        }
        var tooltipOverlay = addTooltipOverlay(container, renderer, scene, camera, controls);

        var resizeObserver = null;
        if (typeof ResizeObserver === 'function') {
            resizeObserver = new ResizeObserver(resize);
            resizeObserver.observe(container);
        } else {
            global.addEventListener('resize', resize);
        }

        return {
            dispose: function () {
                if (disposed) {
                    // idempotent: a second pass would snapshot a context that has been given
                    // back, get nothing, and clear away the still the first pass left
                    return;
                }
                // taken first, while the scene is still whole: everything below frees the
                // geometries and the context it would be drawn from
                // a software renderer holds no context, so its canvas can stay as the still
                var software = renderer.isSoftwareRenderer === true;
                var still = software ? null : snapshot(renderer, scene, camera);
                disposed = true;
                cancelAnimationFrame(frame);
                if (resizeObserver) {
                    resizeObserver.disconnect();
                } else {
                    global.removeEventListener('resize', resize);
                }
                controls.dispose();
                if (tooltipOverlay) { tooltipOverlay.dispose(); }
                scene.traverse(function (object) {
                    if (object.geometry) { object.geometry.dispose(); }
                    var material = object.material;
                    if (!material) { return; }
                    var list = Array.isArray(material) ? material : [material];
                    for (var i = 0; i < list.length; i++) {
                        if (list[i].map) { list[i].map.dispose(); }
                        list[i].dispose();
                    }
                });
                // frees the GPU context, which is the whole point of tearing the scene down
                renderer.dispose();
                renderer.forceContextLoss();
                if (software) {
                    renderer.domElement.className = 'symja-webgl-still';
                } else if (still) {
                    showStill(container, renderer.domElement, still);
                } else {
                    while (container.firstChild) { container.removeChild(container.firstChild); }
                }
            }
        };
    }

    /**
     * Whether this browser will give out a WebGL context at all.
     *
     * <p>
     * Asked only when something has already failed, to tell the two cases apart: a browser that
     * cannot do WebGL, and one that can but could not draw this particular scene.
     */
    function hasWebGL() {
        try {
            var probe = document.createElement('canvas');
            // three.js draws with WebGL 2 only
            return !!probe.getContext('webgl2');
        } catch (error) {
            return false;
        }
    }

    /**
     * Say why there is no picture, in the box where the picture would have been.
     *
     * Every way this can fail used to leave an empty bordered box and a line in the console, so
     * all anyone could report was that the graphic "does not show up" - and the causes need
     * telling apart: a scene that would not build, or three.js never arriving. A browser without
     * WebGL is no failure, see SoftwareRenderer.
     */
    function showFailure(container, message) {
        while (container.firstChild) { container.removeChild(container.firstChild); }
        var note = document.createElement('div');
        note.className = 'symja-webgl-failed';
        note.style.cssText = 'display:flex;align-items:center;justify-content:center;'
            + 'width:100%;height:100%;box-sizing:border-box;padding:10px;'
            + 'font-family:sans-serif;font-size:0.78em;line-height:1.45;color:#777;'
            + 'text-align:center;';
        note.textContent = message;
        container.appendChild(note);
    }

    /** What to say about a scene that would not build. */
    function failureMessage(error) {
        return '3D graphics could not be drawn: ' + error;
    }

    /**
     * A PNG of the scene as it looks right now, or <code>null</code> if one cannot be taken.
     *
     * The renderer is deliberately not created with <code>preserveDrawingBuffer</code> - that
     * costs memory on every frame of every scene - so the drawing buffer only reliably holds a
     * frame until the browser presents it. Rendering and reading the canvas in the same task is
     * what makes this dependable without it; doing it a tick later returns a blank image.
     */
    function snapshot(renderer, scene, camera) {
        try {
            renderer.render(scene, camera);
            return renderer.domElement.toDataURL('image/png');
        } catch (error) {
            // a lost context, or a canvas too large to read back; the caller falls back to
            // clearing the container, which is what this used to do in every case
            return null;
        }
    }

    /**
     * Put the still where the canvas was.
     *
     * A scene is torn down as soon as it leaves the viewport, because a browser allows only a
     * handful of WebGL contexts at once and a gallery holds more 3D cells than that. What used to
     * be left behind was an empty bordered box, which reads as a picture that failed to load - and
     * in a gallery, where the page ends up showing the last cells, that is what a 3D result looks
     * like until you happen to scroll back to it. A still image reads as the picture it is, and
     * scrolling back builds the live scene over it again.
     *
     * Only the canvas is replaced. The flat overlay of a Prolog or Epilog picture, and the legend,
     * are ordinary DOM around it and stay as they are.
     */
    function showStill(container, canvas, dataURL) {
        var image = document.createElement('img');
        image.className = 'symja-webgl-still';
        image.alt = '3D graphic';
        image.src = dataURL;
        // carries the inset positioning of a canvas that does not fill its container
        image.style.cssText = canvas.style.cssText;
        image.style.width = canvas.style.width || (canvas.clientWidth + 'px');
        image.style.height = canvas.style.height || (canvas.clientHeight + 'px');
        if (canvas.parentNode) {
            canvas.parentNode.replaceChild(image, canvas);
        } else {
            container.appendChild(image);
        }
    }

    /** Grid lines on the back faces of the bounding box. */
    function addFaceGrids(parent, box, data, ranges, scaleVector) {
        var THREE = global.THREE;
        var color = typeof data.faceGridsColor === 'number' ? data.faceGridsColor : 0xcccccc;
        var material = new THREE.LineBasicMaterial({ color: color, transparent: true, opacity: 0.8 });
        var min = box.min, max = box.max;
        for (var axis = 0; axis < 3; axis++) {
            var ticks = (data.ticks && data.ticks[axis]) || [];
            var lo = ranges[axis][0];
            var span = ranges[axis][1] - ranges[axis][0];
            if (span <= 0) { continue; }
            for (var t = 0; t < ticks.length; t++) {
                var fraction = (ticks[t].position - lo) / span;
                var value = [min.x, min.y, min.z][axis]
                    + fraction * ([max.x, max.y, max.z][axis] - [min.x, min.y, min.z][axis]);
                var points = [];
                if (axis === 0) {
                    points = [new THREE.Vector3(value, min.y, min.z),
                        new THREE.Vector3(value, max.y, min.z),
                        new THREE.Vector3(value, max.y, min.z),
                        new THREE.Vector3(value, max.y, max.z)];
                } else if (axis === 1) {
                    points = [new THREE.Vector3(min.x, value, min.z),
                        new THREE.Vector3(min.x, value, max.z),
                        new THREE.Vector3(min.x, value, min.z),
                        new THREE.Vector3(max.x, value, min.z)];
                } else {
                    points = [new THREE.Vector3(min.x, min.y, value),
                        new THREE.Vector3(min.x, max.y, value),
                        new THREE.Vector3(min.x, min.y, value),
                        new THREE.Vector3(max.x, min.y, value)];
                }
                parent.add(new THREE.LineSegments(
                    new THREE.BufferGeometry().setFromPoints(points), material));
            }
        }
    }

    function ensureRelative(container) {
        if (global.getComputedStyle(container).position === 'static') {
            container.style.position = 'relative';
        }
    }

    function addOverlay(container, text, color, fontSize) {
        ensureRelative(container);
        var div = document.createElement('div');
        div.style.cssText = 'position:absolute;top:6px;left:0;width:100%;text-align:center;'
            + 'pointer-events:none;font-family:Arial,sans-serif;';
        div.style.color = color;
        div.style.fontSize = fontSize + 'px';
        div.textContent = text;
        container.appendChild(div);
    }

    /**
     * Remember a tooltip on everything an element built.
     *
     * A shape may arrive as a whole group of meshes, and the raycaster answers with whichever one
     * the pointer actually met, so the label has to be on all of them rather than only on the
     * group that holds them.
     */
    function tagTooltip(object, text) {
        if (!object || !text) { return; }
        object.traverse(function (node) { node.userData.symjaTooltip = text; });
    }

    /**
     * A hover label for the scene.
     *
     * The picture is drawn on a canvas, so there is nothing to hang a native tooltip on the way a
     * flat one hangs an SVG title: what is under the pointer has to be worked out by casting a ray
     * into the scene, and the label drawn as an ordinary element over the canvas.
     */
    function addTooltipOverlay(container, renderer, scene, camera, controls) {
        var THREE = global.THREE;
        if (!THREE || typeof THREE.Raycaster !== 'function') { return null; }
        ensureRelative(container);
        var div = document.createElement('div');
        div.style.cssText = 'position:absolute;display:none;z-index:2;pointer-events:none;'
            + 'background:rgba(255,255,255,.92);padding:2px 6px;border:1px solid #999;'
            + 'border-radius:3px;font:12px Arial,sans-serif;color:#222;white-space:pre;';
        container.appendChild(div);

        var raycaster = new THREE.Raycaster();
        var pointer = new THREE.Vector2();
        var pending = 0;
        var dragging = false;
        var canvas = renderer.domElement;

        function hide() {
            div.style.display = 'none';
        }

        function look(event) {
            pending = 0;
            // the canvas is positioned in its own right when the plot has an inset, so the
            // pointer is measured against the canvas rather than against the container
            var box = canvas.getBoundingClientRect();
            if (box.width === 0 || box.height === 0) { return; }
            pointer.x = ((event.clientX - box.left) / box.width) * 2 - 1;
            pointer.y = -((event.clientY - box.top) / box.height) * 2 + 1;
            scene.updateMatrixWorld();
            raycaster.setFromCamera(pointer, camera);
            var hits = raycaster.intersectObjects(scene.children, true);
            for (var i = 0; i < hits.length; i++) {
                var label = hits[i].object && hits[i].object.userData
                    ? hits[i].object.userData.symjaTooltip : null;
                if (label) {
                    var area = container.getBoundingClientRect();
                    div.textContent = label;
                    div.style.display = 'block';
                    div.style.left = (event.clientX - area.left + 12) + 'px';
                    div.style.top = (event.clientY - area.top + 12) + 'px';
                    return;
                }
            }
            hide();
        }

        function onMove(event) {
            // dragging is for turning the scene, not for reading it
            if (dragging) { hide(); return; }
            if (pending) { cancelAnimationFrame(pending); }
            // one look per frame at most, rather than one per mouse event
            pending = requestAnimationFrame(function () { look(event); });
        }

        function onDown() { dragging = true; hide(); }
        function onUp() { dragging = false; }

        canvas.addEventListener('mousemove', onMove);
        canvas.addEventListener('mouseleave', hide);
        canvas.addEventListener('pointerdown', onDown);
        global.addEventListener('pointerup', onUp);

        return {
            dispose: function () {
                if (pending) { cancelAnimationFrame(pending); }
                canvas.removeEventListener('mousemove', onMove);
                canvas.removeEventListener('mouseleave', hide);
                canvas.removeEventListener('pointerdown', onDown);
                global.removeEventListener('pointerup', onUp);
                if (div.parentNode) { div.parentNode.removeChild(div); }
            }
        };
    }

    function addLegend(container, text) {
        ensureRelative(container);
        var div = document.createElement('div');
        div.style.cssText = 'position:absolute;top:10px;right:10px;background:rgba(255,255,255,.85);'
            + 'padding:4px 6px;border:1px solid #ccc;font:12px Arial,sans-serif;pointer-events:none;';
        div.textContent = text;
        container.appendChild(div);
    }

    global.renderSymjaWebGL = renderSymjaWebGL;

    // Snippets emitted before three.js finished loading park themselves on this queue.
    global.SymjaWebGLQueue = global.SymjaWebGLQueue || [];
    global.drainSymjaWebGLQueue = function () {
        var queue = global.SymjaWebGLQueue || [];
        while (queue.length > 0) {
            var entry = queue.shift();
            try {
                renderSymjaWebGL(entry[0], entry[1]);
            } catch (error) {
                // a page carries many graphics, and one that cannot be built must not stop the
                // rest of them from appearing
                console.error('symja_webgl: ' + entry[0] + ': ' + error);
            }
        }
    };
    if (global.THREE) {
        global.drainSymjaWebGLQueue();
    }

})(window);
