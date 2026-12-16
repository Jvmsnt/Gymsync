import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { WorkoutCoachView } from '@/features/workouts/WorkoutCoachView'
import { ExerciseLibraryView } from '@/features/workouts/ExerciseLibraryView'

export function WorkoutsHubView({ isAdmin, members }) {
  return (
    <Tabs defaultValue="coach" className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="text-[11px] font-mono font-semibold uppercase tracking-[0.12em] text-volt">
            Rule-Based Training Engine
          </p>
          <h1 className="font-display mt-1 text-2xl font-bold tracking-tight">Workouts &amp; Exercises</h1>
        </div>
        <TabsList className="bg-card border border-border">
          <TabsTrigger value="coach">Workout Coach</TabsTrigger>
          {isAdmin && <TabsTrigger value="library">Exercise Library</TabsTrigger>}
        </TabsList>
      </div>

      <TabsContent value="coach">
        <WorkoutCoachView key={members.length > 0} members={members} />
      </TabsContent>
      {isAdmin && (
        <TabsContent value="library">
          <ExerciseLibraryView />
        </TabsContent>
      )}
    </Tabs>
  )
}
