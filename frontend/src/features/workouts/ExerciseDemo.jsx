import { useEffect, useRef, useState } from 'react'
import { decompressFrame, parseGIF } from 'gifuct-js'
import { Expand, Pause, Play, RotateCcw } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { credits } from '@/lib/demos'

async function readFrames(file, signal) {
  const response = await fetch('/demos/' + file, { signal })
  if (!response.ok || !response.headers.get('content-type')?.startsWith('image/gif')) {
    throw new Error('Missing exercise GIF')
  }
  const gif = parseGIF(await response.arrayBuffer())
  const frames = gif.frames.filter(frame => frame.image)
  if (!frames.length || gif.lsd.width * gif.lsd.height * frames.length > 8_000_000) {
    throw new Error('Invalid exercise GIF')
  }
  return frames.map(frame => {
    const { patch, dims, delay } = decompressFrame(frame, gif.gct, true)
    if (dims.width !== gif.lsd.width || dims.height !== gif.lsd.height) {
      throw new Error('Expected full GIF frames')
    }
    return { image: new ImageData(patch, dims.width, dims.height), delay }
  })
}

function Playback({ frames, name, playing, setPlaying, positionRef, active, children }) {
  const canvas = useRef(null)

  useEffect(() => {
    if (!active) {
      return
    }
    const context = canvas.current.getContext('2d')
    let timer
    function draw() {
      const frame = frames[positionRef.current]
      context.putImageData(frame.image, 0, 0)
      if (playing && frames.length > 1) {
        timer = setTimeout(() => {
          positionRef.current = (positionRef.current + 1) % frames.length
          draw()
        }, frame.delay)
      }
    }
    draw()
    return () => clearTimeout(timer)
  }, [active, frames, playing, positionRef])

  const first = frames[0].image
  return (
    <div className="overflow-hidden rounded-lg border bg-surface-2">
      <canvas ref={canvas} width={first.width} height={first.height} role="img" aria-label={name + ' demonstration'}
        className="block max-h-[62dvh] w-full object-contain" />
      <div className="flex flex-wrap items-center gap-1 p-1">
        {frames.length === 1 ? <span className="px-2 text-sm">Static hold</span> : (
          <>
            <Button variant="ghost" size="sm" onClick={() => setPlaying(!playing)}>
              {playing ? <Pause /> : <Play />}{playing ? 'Pause' : 'Play'}
            </Button>
            <Button variant="ghost" size="sm" onClick={() => {
              positionRef.current = 0
              canvas.current.getContext('2d').putImageData(first, 0, 0)
              setPlaying(true)
            }}><RotateCcw /> Replay</Button>
          </>
        )}
        {children}
      </div>
    </div>
  )
}

export function ExerciseDemo({ demo }) {
  const [frames, setFrames] = useState(null)
  const [playing, setPlaying] = useState(() => !window.matchMedia('(prefers-reduced-motion: reduce)').matches)
  const [expanded, setExpanded] = useState(false)
  const positionRef = useRef(0)

  useEffect(() => {
    const controller = new AbortController()
    readFrames(demo.file, controller.signal).then(setFrames).catch(() => {
      if (!controller.signal.aborted) {
        setFrames([])
      }
    })
    return () => controller.abort()
  }, [demo.file])

  if (!frames?.length) {
    return <p role="status" className="text-sm text-muted-foreground">
      {frames ? 'Demo unavailable. See the muscle map and form notes below.' : 'Loading demonstration…'}
    </p>
  }

  const playback = { frames, playing, setPlaying, positionRef, name: demo.name }
  const source = credits[demo.source]
  return (
    <div className="space-y-2">
      <Dialog open={expanded} onOpenChange={setExpanded}>
        <Playback {...playback} active={!expanded}>
          <DialogTrigger asChild>
            <Button variant="ghost" size="icon-sm" aria-label="Expand demonstration" className="ms-auto"><Expand /></Button>
          </DialogTrigger>
        </Playback>
        <DialogContent aria-describedby={undefined} className="sm:max-w-3xl max-h-[94dvh] overflow-y-auto overscroll-contain">
          <DialogTitle className="pe-6">{demo.name}</DialogTitle>
          <Playback {...playback} active={expanded} />
        </DialogContent>
      </Dialog>
      <details className="text-xs leading-relaxed text-muted-foreground">
        <summary className="cursor-pointer py-1">Media credits{demo.variant && ' · ' + demo.variant}</summary>
        <p>{source.author} · {source.terms ?
          <a href={source.terms} target="_blank" rel="noreferrer" className="underline">{source.license}</a> : source.license}</p>
        <p>{source.changes}</p>
        {demo.url && <a href={demo.url} target="_blank" rel="noreferrer" className="underline">Original source</a>}
      </details>
    </div>
  )
}
