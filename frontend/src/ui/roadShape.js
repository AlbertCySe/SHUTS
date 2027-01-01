/** Draws a road, given as [latitude, longitude] points, into a picture of `width` by `height` with `space` around it. */
export function fitRoad(line, width, height, space) {
    // Close to the equator a degree east is as long as a degree north, further away it is shorter
    const squeeze = Math.cos((line[0][0] * Math.PI) / 180);
    const flat = ([lat, lon]) => [lon * squeeze, -lat];
    const all = line.map(flat);
    const [left, right] = range(all.map(([x]) => x));
    const [top, bottom] = range(all.map(([, y]) => y));
    const [roomX, roomY] = [width - space.left - space.right, height - space.top - space.bottom];
    const scale = Math.min(roomX / (right - left || 1e-9), roomY / (bottom - top || 1e-9));
    const place = (point) => {
        const [x, y] = flat(point);
        return [
            space.left + (roomX - (right - left) * scale) / 2 + (x - left) * scale,
            space.top + (roomY - (bottom - top) * scale) / 2 + (y - top) * scale,
        ];
    };
    return { points: thin(line.map(place)), place };
}

const range = (values) => values.reduce(([low, high], value) => [Math.min(low, value), Math.max(high, value)], [Infinity, -Infinity]);

/** A road has thousands of points. Those less than a pixel apart cannot be seen. */
const thin = (points) => points.reduce((kept, point, i) => {
    const last = kept[kept.length - 1];
    if (!last || i === points.length - 1 || Math.hypot(point[0] - last[0], point[1] - last[1]) >= 1) kept.push(point);
    return kept;
}, []);

/** The place on the line that is closest to a point: { at, point }, where `at` counts points, such as 3.5 */
export function closest(points, [px, py]) {
    let best = { distance: Infinity };
    for (let i = 0; i < points.length - 1; i += 1) {
        const [[ax, ay], [bx, by]] = [points[i], points[i + 1]];
        const squared = (bx - ax) ** 2 + (by - ay) ** 2;
        const part = squared ? Math.min(1, Math.max(0, ((px - ax) * (bx - ax) + (py - ay) * (by - ay)) / squared)) : 0;
        const point = [ax + part * (bx - ax), ay + part * (by - ay)];
        const distance = Math.hypot(point[0] - px, point[1] - py);
        if (distance < best.distance) best = { distance, at: i + part, point };
    }
    return best;
}

/** The part of the line between two results of `closest`, in either direction */
export function between(points, one, other) {
    const [from, to] = one.at <= other.at ? [one, other] : [other, one];
    return [from.point, ...points.slice(Math.floor(from.at) + 1, Math.ceil(to.at)), to.point];
}

export const pathOf = (points) => `M${points.map(([x, y]) => `${x.toFixed(1)} ${y.toFixed(1)}`).join('L')}`;
