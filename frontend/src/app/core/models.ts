export type ListingStatus = 'DRAFT' | 'ACTIVE' | 'SOLD' | 'EXPIRED' | 'REMOVED';

export type ItemCondition =
  | 'NEW'
  | 'USED_LIKE_NEW'
  | 'USED_GOOD'
  | 'USED_FAIR'
  | 'FOR_PARTS';

export type ListingSort =
  | 'RELEVANCE'
  | 'NEWEST'
  | 'PRICE_ASC'
  | 'PRICE_DESC'
  | 'MOST_VIEWED';

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
}

export interface ListingSummary {
  reference: string;
  title: string;
  price: number;
  currency: string;
  negotiable: boolean;
  condition: ItemCondition;
  governorate: string;
  area: string | null;
  categorySlug: string;
  thumbnailUrl: string | null;
  imageCount: number;
  viewCount: number;
  favoriteCount: number;
  publishedAt: string | null;
}

export interface ListingImage {
  id: number;
  url: string;
  thumbnailUrl: string;
  width: number;
  height: number;
}

export interface ListingDetail {
  reference: string;
  title: string;
  description: string;
  price: number;
  currency: string;
  negotiable: boolean;
  condition: ItemCondition;
  governorate: string;
  area: string | null;
  categorySlug: string;
  status: ListingStatus;
  images: ListingImage[];
  seller: { displayName: string; phone: string | null; memberSince: string };
  viewCount: number;
  favoriteCount: number;
  favoritedByMe: boolean;
  mine: boolean;
  publishedAt: string | null;
  expiresAt: string | null;
}

export interface Category {
  id: number;
  slug: string;
  nameEn: string;
  nameAr: string;
  children: Category[];
}

export interface Account {
  id: number;
  email: string;
  displayName: string;
  phone: string | null;
  role: 'MEMBER' | 'ADMIN';
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  account: Account;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors: Record<string, string>;
}

export interface ListingFormValue {
  categorySlug: string;
  title: string;
  description: string;
  price: number;
  negotiable: boolean;
  condition: ItemCondition;
  governorate: string;
  area: string | null;
}

export interface SearchCriteria {
  q?: string;
  category?: string;
  governorate?: string;
  condition?: ItemCondition;
  minPrice?: number;
  maxPrice?: number;
  negotiableOnly?: boolean;
  sort?: ListingSort;
  page?: number;
  size?: number;
}

/** Display labels, kept in one place so a label change is a one-line edit. */
export const CONDITION_LABELS: Record<ItemCondition, string> = {
  NEW: 'New',
  USED_LIKE_NEW: 'Used — like new',
  USED_GOOD: 'Used — good',
  USED_FAIR: 'Used — fair',
  FOR_PARTS: 'For parts',
};

export const SORT_LABELS: Record<ListingSort, string> = {
  RELEVANCE: 'Most relevant',
  NEWEST: 'Newest first',
  PRICE_ASC: 'Price: low to high',
  PRICE_DESC: 'Price: high to low',
  MOST_VIEWED: 'Most viewed',
};

export const GOVERNORATES = [
  'CAIRO', 'GIZA', 'ALEXANDRIA', 'DAKAHLIA', 'RED_SEA', 'BEHEIRA', 'FAYOUM',
  'GHARBIA', 'ISMAILIA', 'MENOFIA', 'MINYA', 'QALYUBIA', 'NEW_VALLEY', 'SUEZ',
  'ASWAN', 'ASSIUT', 'BENI_SUEF', 'PORT_SAID', 'DAMIETTA', 'SHARQIA',
  'SOUTH_SINAI', 'KAFR_EL_SHEIKH', 'MATROUH', 'LUXOR', 'QENA', 'NORTH_SINAI',
  'SOHAG',
] as const;

export function governorateLabel(value: string): string {
  return value
    .split('_')
    .map((part) => part.charAt(0) + part.slice(1).toLowerCase())
    .join(' ');
}
