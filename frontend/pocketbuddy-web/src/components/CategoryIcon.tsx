import {
  ArrowLeftRight,
  Award,
  Banknote,
  Briefcase,
  Car,
  Coffee,
  CreditCard,
  DollarSign,
  Film,
  Gift,
  GraduationCap,
  HeartPulse,
  Home,
  Landmark,
  MoreHorizontal,
  ShoppingBag,
  TrendingUp,
  Utensils,
  Wallet,
} from 'lucide-react'
import { argbLongToCssHex } from '../domain/currency'

export function CategoryIcon({
  iconKey,
  colorHex,
  size = 38,
}: {
  iconKey?: string | null
  colorHex?: number | null
  size?: number
}) {
  const hex = argbLongToCssHex(colorHex ?? 0xff1f4e3d)
  const iconSize = Math.round(size * 0.47)

  const renderGlyph = () => {
    switch (iconKey) {
      case 'restaurant':
        return <Utensils size={iconSize} />
      case 'local_cafe':
        return <Coffee size={iconSize} />
      case 'directions_car':
        return <Car size={iconSize} />
      case 'shopping_bag':
        return <ShoppingBag size={iconSize} />
      case 'home':
        return <Home size={iconSize} />
      case 'movie':
        return <Film size={iconSize} />
      case 'medical_services':
        return <HeartPulse size={iconSize} />
      case 'school':
        return <GraduationCap size={iconSize} />
      case 'card_giftcard':
      case 'redeem':
        return <Gift size={iconSize} />
      case 'work':
        return <Briefcase size={iconSize} />
      case 'emoji_events':
        return <Award size={iconSize} />
      case 'trending_up':
        return <TrendingUp size={iconSize} />
      case 'attach_money':
        return <DollarSign size={iconSize} />
      case 'payments':
        return <Banknote size={iconSize} />
      case 'account_balance':
        return <Landmark size={iconSize} />
      case 'account_balance_wallet':
      case 'wallet':
        return <Wallet size={iconSize} />
      case 'credit_card':
        return <CreditCard size={iconSize} />
      case 'transfer':
        return <ArrowLeftRight size={iconSize} />
      default:
        return <MoreHorizontal size={iconSize} />
    }
  }

  return (
    <span
      className="inline-flex items-center justify-center rounded-full shrink-0"
      style={{
        width: size,
        height: size,
        backgroundColor: `${hex}1A`,
        color: hex,
      }}
      aria-hidden="true"
    >
      {renderGlyph()}
    </span>
  )
}
