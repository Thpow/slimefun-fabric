import { writeFile } from 'node:fs/promises';
import { isDeepStrictEqual as same } from 'node:util';

const word = item => item ? [item.type, item.name, item.count, ...item.lore].join(' / ') : '(empty)';
const escape = value => String(value).replaceAll('|', '\\|').replaceAll('\n', ' ');

function formatter(value) {
  if (value == null) return '(none)';
  if (typeof value === 'object' && 'title' in value && Array.isArray(value.slots)) {
    return [`Title: ${value.title} (${value.size} slots)`,
      ...value.slots.map(item => `  [${item.slot}] ${word(item)}`)].join('\n');
  }
  return typeof value === 'string' ? value : JSON.stringify(value, null, 2);
}

function details(title, paper, fabric) {
  const evidence = (side, value) => `${side}:\n${formatter(value)}`;
  return [
    `<details><summary>${title}</summary>`, '', '~~~~text',
    evidence('Paper', paper), '', evidence('Fabric', fabric), '~~~~', '', '</details>', '',
  ].join('\n');
}

export async function writeReport({ metadata, targets, output, raw }) {
  const names = [...new Set(Object.values(targets).flatMap(target => target.results.map(result => result.name)))];
  const rows = names.map(name => {
    const paper = targets.paper?.results.find(result => result.name === name);
    const fabric = targets.fabric?.results.find(result => result.name === name);
    const fields = [...new Set([...Object.keys(paper?.evidence ?? {}), ...Object.keys(fabric?.evidence ?? {})])]
      .filter(key => !same(paper?.evidence[key], fabric?.evidence[key]));
    const comparison = !paper || !fabric ? '—'
      : paper.status === fabric.status && same(paper.error, fabric.error) && !fields.length ? 'Match' : 'Diff';
    return { name, paper, fabric, fields, comparison };
  });
  const markdown = [
    '# Slimefun client playthrough report', '',
    `- Run: ${metadata.timestamp}`,
    `- Fabric commit: ${metadata.fabricSha}${metadata.fabricDirty ? ' (dirty checkout)' : ''}`,
    `- Paper baseline: ${Object.entries(metadata.baseline).map(([name, version]) => `${name} ${version}`).join(', ')}`,
    '- Flat worlds, survival players, administrative item/research provisioning; all placements, container clicks and breaks use TCP clients.',
    '- A diff is an observation, not a parity verdict. By design, GUI chrome and item presentation count as differences. “Error” means the scenario could not complete; treat it as inconclusive unless the underlying outcome is clear from the evidence.',
    '',
    ...Object.entries(targets).filter(([, target]) => target.error).map(([side, target]) => `- **${side} run error:** ${escape(target.error)}`),
    '', '| Scenario | Paper | Fabric | Comparison |', '| --- | --- | --- | --- |',
    ...rows.map(row => `| ${escape(row.name)} | ${row.paper?.status ?? 'not run'} | ${row.fabric?.status ?? 'not run'} | ${row.comparison} |`),
    '',
  ];
  const errors = rows.filter(row => row.paper?.error || row.fabric?.error);
  if (errors.length) {
    markdown.push('## Scenario errors', '');
    for (const row of errors) {
      markdown.push(details(row.name, row.paper?.error, row.fabric?.error));
    }
  }
  markdown.push('## Observed differences', '');
  for (const row of rows.filter(row => row.comparison === 'Diff')) {
    markdown.push(`### ${row.name}`, '');
    const first = row.fields.filter(field => !['placed', 'provisioned', 'chat'].includes(field));
    for (const field of [...first, ...row.fields.filter(field => !first.includes(field))]) {
      markdown.push(details(field, row.paper.evidence[field], row.fabric.evidence[field]));
    }
  }
  await Promise.all([
    writeFile(output, markdown.join('\n').replace(/[^\S\n]+$/gm, '').trimEnd() + '\n'),
    writeFile(raw, JSON.stringify({ metadata, targets, comparison: rows.map(({ name, fields, comparison }) => ({ name, fields, comparison })) }, null, 2) + '\n'),
  ]);
}
