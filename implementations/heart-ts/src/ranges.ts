// Ranges from state (HAL-SCHEMA-FORMS-HR Rule 8): a property's choices are every number between its bounds.
// Each bound points into the owning resource's state, or names another field of the form as `{name}`.
import { Json, JsonObject, listOf, resolve, stringOf } from "./json";
import { fillPointer } from "./template";

const NAMED = /^\{([^}]+)\}$/;

/** Each bound JSON Schema names, with how a value meets it. */
const KEYWORDS: [string, (value: number, bound: number) => boolean][] = [
    ["minimum", (value, bound) => value >= bound],
    ["exclusiveMinimum", (value, bound) => value > bound],
    ["maximum", (value, bound) => value <= bound],
    ["exclusiveMaximum", (value, bound) => value < bound],
];
const LOWER = new Set(["minimum", "exclusiveMinimum"]);

interface Bound { keyword: string; bound: number; meets: (value: number, bound: number) => boolean }

/** What [rangeMisfit] needs of one property. */
interface RangeCheck { property: string; sent: Json | undefined; required: boolean; range: JsonObject; state: Json; fields: JsonObject }

const numberOf = (value: Json | undefined): number | undefined => (typeof value === "number" ? value : undefined);

/** Each bound of [range] as a number now, a field not filled left out; undefined when one gives no number. */
function boundsOf(range: JsonObject, state: Json, fields: JsonObject): Bound[] | undefined {
    const bounds: Bound[] = [];
    for (const [keyword, meets] of KEYWORDS) {
        const at = stringOf(range[keyword]);
        if (at === undefined) continue;
        const field = NAMED.exec(at)?.[1];
        if (field !== undefined && fields[field] === undefined) continue;
        const bound = numberOf(field === undefined ? resolve(state, fillPointer(at, fields)) : fields[field]);
        if (bound === undefined) return undefined;
        bounds.push({ keyword, bound, meets });
    }
    return bounds;
}

/** Whether some number meets every bound: no lower bound above an upper one, nor at it when either is open. */
function meetable(bounds: Bound[]): boolean {
    const lows = bounds.filter((b) => LOWER.has(b.keyword));
    const highs = bounds.filter((b) => !LOWER.has(b.keyword));
    return lows.every((low) => highs.every((high) => low.meets(high.bound, low.bound) && high.meets(low.bound, high.bound)));
}

const within = (value: Json, bounds: Bound[]): boolean => {
    const number = numberOf(value);
    return number !== undefined && bounds.every((b) => b.meets(number, b.bound));
};

/** A sentence if a sent value is outside its range, or a required property has no number it may be now. */
export function rangeMisfit({ property, sent, required, range, state, fields }: RangeCheck): string | undefined {
    const found = boundsOf(range, state, fields);
    const bounds = found && meetable(found) ? found : undefined;
    if (sent === undefined) return required && !bounds ? `${property} has no choices now` : undefined;
    const outside = listOf(sent).find((v) => !bounds || !within(v, bounds));
    return outside === undefined ? undefined : `${property}: ${String(outside)} is not one of the choices`;
}
