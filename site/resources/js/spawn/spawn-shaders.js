export class SpawnShaders {
    static WORLD_VERTEX = `
        in float layer;
        in vec4 shade;
        out vec2 vUv;
        out vec4 vShade;
        out float vDistance;
        flat out float vLayer;

        void main() {
            vUv = uv;
            vLayer = layer;
            vShade = shade;
            vec4 view = modelViewMatrix * vec4(position, 1.0);
            vDistance = -view.z;
            gl_Position = projectionMatrix * view;
        }
    `;

    static WORLD_FRAGMENT = `
        precision highp sampler2DArray;
        uniform sampler2DArray blocks;
        uniform float night;
        uniform float time;
        uniform float water;
        uniform vec3 haze;
        in vec2 vUv;
        in vec4 vShade;
        in float vDistance;
        flat in float vLayer;
        out vec4 color;

        void main() {
            bool isWater = abs(vLayer - water) < 0.5;
            vec2 tile = isWater ? vec2(vUv.x, fract(vUv.y + floor(time * 10.0) / 16.0)) : vUv;
            vec4 texel = texture(blocks, vec3(tile, vLayer));
            vec3 base = pow(texel.rgb, vec3(2.2));
            vec4 shade = clamp(vShade, 0.0, 1.0);
            float lamp = pow(shade.y, 2.6);

            vec3 day = vec3(0.60, 0.60, 0.62) * shade.x + vec3(1.20, 1.02, 0.74) * shade.z;
            vec3 dark = vec3(0.06, 0.085, 0.20) * shade.x;
            vec3 warm = vec3(1.30, 0.70, 0.30) * lamp * shade.x;
            vec3 light = mix(day + warm * 0.30, dark + warm, night);
            vec3 lit = base * light;
            vec3 glow = base * mix(1.15, 2.1, night);
            vec3 result = mix(lit, glow, isWater ? 0.55 : shade.w);

            result = mix(result, haze, smoothstep(40.0, 190.0, vDistance) * 0.45);
            result = result / (result + 0.72) * 1.62;
            color = vec4(pow(result, vec3(1.0 / 2.2)), texel.a);
        }
    `;

    static SKY_VERTEX = `
        out vec3 vDirection;

        void main() {
            vDirection = position;
            gl_Position = (projectionMatrix * mat4(mat3(modelViewMatrix)) * vec4(position, 1.0)).xyww;
        }
    `;

    static SKY_FRAGMENT = `
        uniform float night;
        in vec3 vDirection;
        out vec4 color;

        float hash(vec3 cell) {
            return fract(sin(dot(cell, vec3(12.9898, 78.233, 37.719))) * 43758.5453);
        }

        void main() {
            vec3 direction = normalize(vDirection);
            float up = clamp(direction.y, 0.0, 1.0);
            vec3 day = mix(vec3(0.74, 0.86, 1.0), vec3(0.32, 0.55, 0.96), pow(up, 0.7));
            vec3 dark = mix(vec3(0.07, 0.08, 0.18), vec3(0.015, 0.02, 0.06), up);

            if (direction.y > 0.05) {
                vec2 cloud = floor(direction.xz / direction.y * 5.0);
                float cover = hash(vec3(floor(cloud / vec2(3.0, 2.0)), 1.0));
                day = mix(day, vec3(1.0), step(0.72, cover) * 0.75);
            }

            float star = step(0.9965, hash(floor(direction * 90.0)));
            color = vec4(mix(day, dark + star * 0.8, night), 1.0);
        }
    `;

    static BEAM_VERTEX = `
        out float vHeight;

        void main() {
            vHeight = position.y;
            gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
        }
    `;

    static BEAM_FRAGMENT = `
        uniform vec3 tint;
        uniform float strength;
        uniform float time;
        in float vHeight;
        out vec4 color;

        void main() {
            float pulse = 0.86 + 0.14 * step(0.5, fract(vHeight * 0.125 - time * 0.7));
            color = vec4(tint, strength * pulse);
        }
    `;
}
