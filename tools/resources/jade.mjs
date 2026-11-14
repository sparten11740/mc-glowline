// What Glowline's lines in Jade's tooltip say (compat/jade), and the names Jade's settings give them.
/** Writes the names of Glowline's lines in Jade's tooltip. */
export function jadeResources(out) {
  const { modId } = out;
  out.lang({
    [`config.jade.plugin_${modId}.strip`]: "LED Strip",
    [`config.jade.plugin_${modId}.panel`]: "LED Panel",
    [`${modId}.jade.strips`]: "Strips: %s",
    [`${modId}.jade.alarm_armed`]: "Alarm on",
    [`${modId}.jade.alarm_ringing`]: "Alarm!",
  });
}
