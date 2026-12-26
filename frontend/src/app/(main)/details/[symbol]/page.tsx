import Link from "next/link"
import { Suspense } from "react"
import {
  Breadcrumb,
  BreadcrumbItem,
  BreadcrumbLink,
  BreadcrumbList,
  BreadcrumbPage,
  BreadcrumbSeparator,
} from "@/components/ui/breadcrumb"
import { Button } from "@/components/ui/button"
import { Separator } from "@/components/ui/separator"
import { Bot } from "lucide-react"
import { PriceChart } from "@/components/details/price-chart"
import { KeyStats } from "@/components/details/key-stats"
import { NewsFeed, NewsFeedSkeleton } from "@/components/news/news-feed"
import { LivePrice } from "@/components/details/live-price"
import { QuoteMeta } from "@/components/details/quote-meta"
import { FollowButton } from "@/components/details/follow-button"
import { CreateAlertDialog } from "@/components/alerts/create-alert-dialog"
import { getStockData } from "@/services/stock/stock-service"
import { getUserIdByAuth0Id } from "@/services/user-service"
import { isFollowing } from "@/services/watchlist/watchlist-items-service"
import { getSession } from "@/lib/auth/session"

export default async function DetailsPage({
  params,
}: {
  params: Promise<{ symbol: string }>
}) {
  const { symbol } = await params
  const upperSymbol = symbol.toUpperCase()

  const [stock, session] = await Promise.all([
    getStockData(upperSymbol),
    getSession(),
  ])

  let initialFollowing = false
  if (session?.user?.sub) {
    const userId = await getUserIdByAuth0Id(session.user.sub)
    if (userId) {
      initialFollowing = await isFollowing(userId, upperSymbol)
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-col gap-2">
        <Breadcrumb>
          <BreadcrumbList className="text-xs">
            <BreadcrumbItem>
              <BreadcrumbLink asChild>
                <Link href="/dashboard">HOME</Link>
              </BreadcrumbLink>
            </BreadcrumbItem>
            <BreadcrumbSeparator />
            <BreadcrumbItem>
              <BreadcrumbPage>
                {upperSymbol} · {stock.exchange}
              </BreadcrumbPage>
            </BreadcrumbItem>
          </BreadcrumbList>
        </Breadcrumb>

        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-3">
            {stock.logo && (
              <img
                src={stock.logo}
                alt={stock.name}
                className="size-8 rounded-md"
              />
            )}
            <h1 className="text-lg font-bold tracking-tight text-foreground sm:text-xl">
              {stock.name}
            </h1>
          </div>
          <div className="flex items-center gap-2">
            <FollowButton symbol={upperSymbol} initialFollowing={initialFollowing} />
            <CreateAlertDialog symbol={upperSymbol} />
            <Button
              variant="outline"
              size="sm"
              className="h-7 gap-1 text-xs"
              asChild
            >
              <Link href={`/conversation?prompt=${encodeURIComponent(upperSymbol)}`}>
                <Bot className="size-4" />
                Analyze
              </Link>
            </Button>
          </div>
        </div>
      </div>

      <Separator />

      <div className="flex flex-col gap-6 lg:flex-row lg:gap-4">
        {/* Main content */}
        <div className="flex-1 space-y-6">
          <div className="space-y-2">
            {/* Live Price */}
            <LivePrice
              symbol={upperSymbol}
              initialPrice={stock.price}
              initialChange={stock.changeDollar}
              initialChangePercent={stock.changePercent}
              previousClose={stock.previousClose}
            />

            {stock.price > 0 && <QuoteMeta currency="USD" />}

            {/* Chart */}
            <PriceChart symbol={upperSymbol} />
          </div>

          {/* Key Stats */}
          <KeyStats data={stock.keyStats} />
        </div>

        <div
          aria-hidden
          className="hidden w-px self-stretch bg-muted-foreground/20 lg:block"
        />

        {/* Sidebar */}
        <div className="w-full space-y-6 lg:w-80 xl:w-96 2xl:w-[34rem]">
          <Suspense fallback={<NewsFeedSkeleton compact />}>
            <NewsFeed symbol={upperSymbol} compact />
          </Suspense>
        </div>
      </div>
    </div>
  )
}
