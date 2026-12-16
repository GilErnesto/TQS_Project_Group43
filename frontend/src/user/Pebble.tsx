import { pebbleSvg } from './pebbleSvg'

export function Pebble({ size, label }: { size: number; label: string }) {
  return <span className="pebble" dangerouslySetInnerHTML={{ __html: pebbleSvg(size, label) }} />
}
