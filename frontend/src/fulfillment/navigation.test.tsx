import { act, render, screen } from '@testing-library/react';
import { MemoryRouter, useNavigate, useLocation } from 'react-router';
import { describe, expect, it } from 'vitest';
import samples from '../test/fixtures/fulfillment.json';
import { detailUrl, parseDetail } from './navigation';

const order = samples.events.order;

describe('fulfillment navigation', () => {
  it('opens/closes a deep link while preserving list filters', () => {
    const opened = detailUrl('/orders', '?limit=50&sku=A%26B', order.orderId);
    expect(parseDetail('/orders', opened.split('?')[1]!)).toMatchObject({ orderId: order.orderId });
    expect(detailUrl('/orders', opened.split('?')[1]!, null)).toBe('/orders?limit=50&sku=A%26B');
    expect(parseDetail('/orders', '?orderId=invalid').invalidOrderId).toBe(true);
    expect(() => detailUrl('/orders', '', 'invalid')).toThrow('Invalid orderId');
  });
  it('re-parses detail when navigating browser history backward/forward', async () => {
    function DetailProbe() {
      const navigate = useNavigate();
      const location = useLocation();
      const detail = parseDetail(location.pathname, location.search);
      return <>
        <output data-testid="detail">{detail.orderId ?? 'closed'}:{detail.list.filters.sku}</output>
        <button onClick={() => void navigate(-1)}>Back</button>
        <button onClick={() => void navigate(1)}>Forward</button>
      </>;
    }
    const { unmount } = render(<MemoryRouter initialEntries={[
      '/orders?sku=original', detailUrl('/orders', '?sku=original', order.orderId),
    ]}><DetailProbe /></MemoryRouter>);
    expect(screen.getByTestId('detail')).toHaveTextContent(`${order.orderId}:original`);
    await act(async () => { screen.getByText('Back').click(); });
    expect(screen.getByTestId('detail')).toHaveTextContent('closed:original');
    await act(async () => { screen.getByText('Forward').click(); });
    expect(screen.getByTestId('detail')).toHaveTextContent(`${order.orderId}:original`);
    unmount();
  });
});
