package io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox

import com.dokar.quickjs.quickJs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class SchemaValidationResult(
    val success: Boolean,
    val errors: List<String> = emptyList(),
)

/**
 * Isolated QuickJS sandbox for pure-compute JS execution:
 * - MVU `schema.ts` validation (via [TypeScriptStripper] + Zod-compatible validator)
 * - Native ES2020 RegExp execution (including CJK & lookbehind)
 *
 * Visual HTML/Vue status-bar rendering is intentionally kept out of QuickJS and reserved for M4 WebView.
 */
object QuickJsSandbox {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun evaluateString(script: String): String = quickJs {
        evaluate<String>(script)
    }

    suspend fun evaluateJsRegexReplace(
        input: String,
        pattern: String,
        flags: String,
        replacement: String,
    ): String = quickJs {
        val inputJson = JsonPrimitive(input).toString()
        val patternJson = JsonPrimitive(pattern).toString()
        val flagsJson = JsonPrimitive(flags).toString()
        val replacementJson = JsonPrimitive(replacement).toString()
        evaluate<String>(
            """
            (() => {
                const re = new RegExp($patternJson, $flagsJson);
                return $inputJson.replace(re, $replacementJson);
            })()
            """.trimIndent(),
        )
    }

    suspend fun validateMvuSchema(
        schemaTsSource: String,
        rootSchemaSymbol: String,
        statDataJson: String,
    ): SchemaValidationResult {
        val strippedJs = TypeScriptStripper.strip(schemaTsSource)
        val statJsonLiteral = JsonPrimitive(statDataJson).toString()
        val script = """
            $ZOD_LITE_PRELUDE
            $strippedJs
            (() => {
                const target = JSON.parse($statJsonLiteral);
                const result = $rootSchemaSymbol.safeParse(target);
                return JSON.stringify(result);
            })()
        """.trimIndent()

        val rawResult = quickJs { evaluate<String>(script) }
        val obj = json.parseToJsonElement(rawResult).jsonObject
        val success = obj["success"]?.jsonPrimitive?.booleanOrNull == true
        val errors = (obj["errors"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content }
            ?: emptyList()
        return SchemaValidationResult(success = success, errors = errors)
    }

    /**
     * Minimal Zod v3 chainable API subset for M0 spike verification.
     * M3 will bundle the official MIT `zod` standalone distribution.
     */
    private const val ZOD_LITE_PRELUDE = """
        const z = (() => {
            function makeSchema(validateFn) {
                const schema = {
                    _optional: false,
                    _hasDefault: false,
                    _defaultValue: undefined,
                    _validate(value, path, errors) {
                        if (value === undefined) {
                            if (schema._hasDefault) return typeof schema._defaultValue === 'function' ? schema._defaultValue() : schema._defaultValue;
                            if (schema._optional) return undefined;
                            errors.push((path || '<root>') + ': Required');
                            return undefined;
                        }
                        return validateFn(value, path, errors);
                    },
                    optional() {
                        const next = makeSchema(validateFn);
                        next._optional = true;
                        next._hasDefault = schema._hasDefault;
                        next._defaultValue = schema._defaultValue;
                        return next;
                    },
                    default(val) {
                        const next = makeSchema(validateFn);
                        next._optional = true;
                        next._hasDefault = true;
                        next._defaultValue = val;
                        return next;
                    },
                    safeParse(input) {
                        const errors = [];
                        const data = schema._validate(input, '', errors);
                        return errors.length === 0
                            ? { success: true, data, errors: [] }
                            : { success: false, errors };
                    }
                };
                return schema;
            }

            return {
                string() {
                    return makeSchema((v, path, errors) => {
                        if (typeof v !== 'string') errors.push((path || '<root>') + ': Expected string');
                        return v;
                    });
                },
                boolean() {
                    return makeSchema((v, path, errors) => {
                        if (typeof v !== 'boolean') errors.push((path || '<root>') + ': Expected boolean');
                        return v;
                    });
                },
                number() {
                    const rules = [];
                    const build = () => makeSchema((v, path, errors) => {
                        if (typeof v !== 'number' || Number.isNaN(v)) {
                            errors.push((path || '<root>') + ': Expected number');
                            return v;
                        }
                        for (const r of rules) r(v, path || '<root>', errors);
                        return v;
                    });
                    const api = build();
                    const attach = (target) => {
                        target.int = () => { rules.push((v, p, e) => { if (!Number.isInteger(v)) e.push(p + ': Expected integer'); }); return attach(build()); };
                        target.min = (m) => { rules.push((v, p, e) => { if (v < m) e.push(p + ': Must be >= ' + m); }); return attach(build()); };
                        target.max = (m) => { rules.push((v, p, e) => { if (v > m) e.push(p + ': Must be <= ' + m); }); return attach(build()); };
                        return target;
                    };
                    return attach(api);
                },
                enum(values) {
                    return makeSchema((v, path, errors) => {
                        if (!values.includes(v)) errors.push((path || '<root>') + ': Invalid enum value ' + JSON.stringify(v));
                        return v;
                    });
                },
                array(itemSchema) {
                    return makeSchema((v, path, errors) => {
                        if (!Array.isArray(v)) {
                            errors.push((path || '<root>') + ': Expected array');
                            return v;
                        }
                        return v.map((item, idx) => itemSchema._validate(item, (path || '') + '[' + idx + ']', errors));
                    });
                },
                object(shape) {
                    return makeSchema((v, path, errors) => {
                        if (typeof v !== 'object' || v === null || Array.isArray(v)) {
                            errors.push((path || '<root>') + ': Expected object');
                            return v;
                        }
                        const out = {};
                        for (const key of Object.keys(shape)) {
                            const childPath = path ? (path + '.' + key) : key;
                            out[key] = shape[key]._validate(v[key], childPath, errors);
                        }
                        return out;
                    });
                }
            };
        })();
    """
}
