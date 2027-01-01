import { townsOf } from './format';
import { between, closest, fitRoad, pathOf } from './roadShape';
import styles from './RoadMap.module.css';
import useMedia from './useMedia';
import VehicleIcon from './VehicleIcon';

const SPACE = { left: 44, right: 44, top: 58, bottom: 42 };

/**
 * A highway as it runs on a map, north at the top. `line` is its shape, `from` and `to` are where the vehicle entered
 * and where it is now, all as [latitude, longitude]. Drawn here, so no map service learns where vehicles are.
 */
export default function RoadMap({ name, line, from, to, type, label }) {
    const [width, height] = useMedia('(min-width: 600px)') ? [620, 282] : [360, 270];
    const { points, place } = fitRoad(line, width, height, SPACE);
    const entered = from && closest(points, place(from));
    const now = to && closest(points, place(to));
    const ends = [points[0], points[points.length - 1]];
    return (
        <figure className={styles.map}>
            <svg role="img" aria-label={label} viewBox={`0 0 ${width} ${height}`}>
                <path d={pathOf(points)} className={styles.edge} />
                <path d={pathOf(points)} className={styles.road} />
                {now && <path d={pathOf(between(points, entered, now))} className={styles.driven} />}
                {townsOf(name).map((town, i) => (
                    <Town key={town} name={town} at={ends[i]} points={points} vehicle={now?.point} width={width} height={height} />
                ))}
                {now && <Pin at={now.point} type={type} width={width} />}
            </svg>
            <figcaption>© OpenStreetMap contributors</figcaption>
        </figure>
    );
}

/** One end of the road with its name */
function Town({ name, at, ...around }) {
    const [x, y, anchor] = roomFor(name, at, around);
    return (
        <g>
            <circle cx={at[0]} cy={at[1]} r="5" className={styles.town} />
            <text x={x} y={y} textAnchor={anchor} className={styles.name}>{name}</text>
        </g>
    );
}

/** Where a name fits best: above, below or beside its place. It must not be under the vehicle, and better not on the road. */
function roomFor(name, [x, y], { points, vehicle, width, height }) {
    const long = name.length * 8.5;
    const overlaps = (box, left, top, right, bottom) => box.left < right && box.right > left && box.top < bottom && box.bottom > top;
    const anchor = x < width * 0.25 ? 'start' : x > width * 0.75 ? 'end' : 'middle';
    const sign = vehicle && signOf(vehicle, width);
    const cost = ([textX, textY, side]) => {
        const left = textX - { start: 0, middle: long / 2, end: long }[side];
        const box = { left, right: left + long, top: textY - 12, bottom: textY + 4 };
        return (box.left < 2 || box.right > width - 2 || box.bottom > height - 2 ? 100 : 0)
            + (vehicle && overlaps(box, sign - 2, vehicle[1] - 53, sign + 60, vehicle[1] - 14) ? 100 : 0)
            + (vehicle && overlaps(box, vehicle[0] - 9, vehicle[1] - 15, vehicle[0] + 9, vehicle[1] + 9) ? 100 : 0)
            + (overlaps(box, width - 190, height - 24, width, height) ? 10 : 0) // the source of the map
            + (points.some(([px, py]) => overlaps(box, px - 4, py - 4, px + 4, py + 4)) ? 1 : 0);
    };
    const places = [[x, y - 13, anchor], [x, y + 24, anchor], [x + 14, y + 5, 'start'], [x - 14, y + 5, 'end']];
    if (vehicle) places.push([sign + 66, y + 5, 'start'], [sign - 8, y + 5, 'end']);
    return places.reduce((best, one) => (cost(one) < cost(best) ? one : best));
}

/** The left side of the sign above the vehicle, which is 58 wide */
const signOf = ([x], width) => Math.min(width - 62, Math.max(4, x - 29));

function Pin({ at: [x, y], type, width }) {
    const left = signOf([x], width);
    return (
        <g>
            <path d={`M${x - 6} ${y - 17}l6 9 6-9z`} className={styles.point} />
            <rect x={left} y={y - 51} width="58" height="35" rx="7" className={styles.sign} />
            <g transform={`translate(${left + 11} ${y - 45})`}><VehicleIcon type={type} ground="var(--panel)" /></g>
            <circle cx={x} cy={y} r="6.5" className={styles.vehicle} />
        </g>
    );
}
